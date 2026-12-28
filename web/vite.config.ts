import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { defineConfig, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';

const CALENDARIO_JSON_PATH = resolve(__dirname, 'src/data/calendario-ufc.json');

function emitCalendarioJsonPlugin(): Plugin {
  return {
    name: 'emit-calendario-ufc-json',
    generateBundle() {
      this.emitFile({
        type: 'asset',
        fileName: 'calendario-ufc.json',
        source: readFileSync(CALENDARIO_JSON_PATH, 'utf-8'),
      });
    },
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        if (req.url?.split('?')[0].endsWith('/calendario-ufc.json')) {
          res.setHeader('Content-Type', 'application/json; charset=utf-8');
          res.end(readFileSync(CALENDARIO_JSON_PATH, 'utf-8'));
          return;
        }
        next();
      });
    },
  };
}

export default defineConfig({
  base: process.env.VITE_BASE_PATH || '/',
  plugins: [
    react(),
    emitCalendarioJsonPlugin(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['favicon.svg'],
      manifest: {
        name: 'SIGAA de Bolso — Facilita',
        short_name: 'SIGAA de Bolso',
        description:
          'Transforme o PDF do Atestado de Matrícula da UFC em agenda no Google Agenda, arquivo .ics e papel de parede da semana — 100% no navegador.',
        theme_color: '#0F1115',
        background_color: '#0F1115',
        display: 'standalone',
        lang: 'pt-BR',
        icons: [
          {
            src: 'favicon.svg',
            sizes: 'any',
            type: 'image/svg+xml',
            purpose: 'any maskable',
          },
        ],
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,svg,mjs,json}'],
      },
    }),
  ],
  build: {
    target: 'es2022',
  },
  server: {
    port: 5173,
    host: true,
  },
  preview: {
    port: 4173,
    host: '127.0.0.1',
    strictPort: true,
  },
});

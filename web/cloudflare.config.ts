export default {
  worker: {
    name: 'facilita-agenda',
    compatibilityDate: '2026-12-23',
    triggers: [
      { type: 'fetch', pattern: 'facilita.dev/agenda*', zone: 'facilita.dev' },
      { type: 'fetch', pattern: 'www.facilita.dev/agenda*', zone: 'facilita.dev' },
    ],
    assets: {
      basePath: '/agenda',
      notFoundHandling: 'single-page-application',
    },
  },
};

import type { ThemeMode } from '../../../lib/theme';
import { WEEKDAY_SHORT, type CourseSection, type Weekday } from './types';

interface WallpaperPalette {
  bg: string;
  surface: string;
  surfaceElevated: string;
  border: string;
  text: string;
  textSecondary: string;
  textMuted: string;
  series: string[];
}

// Paleta espelhada de tokens.css (Direção 02. Instrumento) para renderização em Canvas 2D
const PALETTES: Record<ThemeMode, WallpaperPalette> = {
  dark: {
    bg: '#0F1115',
    surface: '#161920',
    surfaceElevated: '#1E222B',
    border: '#282E3A',
    text: '#ECEDF0',
    textSecondary: '#C1C7D2',
    textMuted: '#8F98A8',
    series: ['#2EC4B6', '#F0A24B', '#4CD4A0', '#F2C14E', '#F07178', '#8F98A8'],
  },
  light: {
    bg: '#D2D7DE',
    surface: '#DFE3E9',
    surfaceElevated: '#E7EBF0',
    border: '#ACB5C2',
    text: '#12161F',
    textSecondary: '#2B3342',
    textMuted: '#444F61',
    series: ['#08665C', '#8E4D08', '#105C41', '#754B04', '#9A2630', '#444F61'],
  },
};

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  width: number,
  height: number,
  radius: number
): void {
  ctx.beginPath();
  ctx.roundRect(x, y, width, height, radius);
}

function truncateText(ctx: CanvasRenderingContext2D, text: string, maxWidth: number): string {
  if (ctx.measureText(text).width <= maxWidth) return text;
  let clipped = text;
  while (clipped.length > 1 && ctx.measureText(`${clipped}…`).width > maxWidth) {
    clipped = clipped.slice(0, -1);
  }
  return `${clipped}…`;
}

/**
 * Renderiza a grade semanal em PNG 1080×1920 (9:16, papel de parede para tela de bloqueio)
 * seguindo o tema Dark ou Light fosco da direção 02. Instrumento.
 */
export function renderScheduleWallpaperDataUrl(
  courses: CourseSection[],
  semesterId: string,
  mode: ThemeMode
): string {
  const width = 1080;
  const height = 1920;
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;

  const ctx = canvas.getContext('2d');
  if (!ctx) {
    throw new Error('Não foi possível inicializar o Canvas 2D para gerar a imagem.');
  }

  const palette = PALETTES[mode];
  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, width, height);

  const hasSaturday = courses.some((c) => c.slots.some((s) => s.weekday === 7));
  const days: Weekday[] = hasSaturday ? [2, 3, 4, 5, 6, 7] : [2, 3, 4, 5, 6];

  const padX = 56;
  const topY = 180;
  const footerY = height - 96;

  // Cabeçalho
  ctx.fillStyle = palette.text;
  ctx.font = '700 44px "IBM Plex Sans", system-ui, sans-serif';
  ctx.fillText(`Grade ${semesterId}`, padX, topY);

  ctx.fillStyle = palette.textMuted;
  ctx.font = '500 24px "IBM Plex Mono", monospace';
  ctx.fillText(`${courses.length} disciplinas · UFC`, padX, topY + 42);

  // Colunas por dia
  const gridTop = topY + 96;
  const gridBottom = footerY - 56;
  const gridHeight = gridBottom - gridTop;
  const colGap = 16;
  const totalWidth = width - padX * 2;
  const colWidth = (totalWidth - colGap * (days.length - 1)) / days.length;

  days.forEach((day, idx) => {
    const x = padX + idx * (colWidth + colGap);

    drawRoundedRect(ctx, x, gridTop, colWidth, gridHeight, 12);
    ctx.fillStyle = palette.surface;
    ctx.fill();
    ctx.strokeStyle = palette.border;
    ctx.lineWidth = 2;
    ctx.stroke();

    // Título do dia
    drawRoundedRect(ctx, x, gridTop, colWidth, 64, 12);
    ctx.fillStyle = palette.surfaceElevated;
    ctx.fill();

    ctx.fillStyle = palette.textSecondary;
    ctx.font = '700 24px "IBM Plex Sans", system-ui, sans-serif';
    ctx.fillText(WEEKDAY_SHORT[day].toUpperCase(), x + 18, gridTop + 40);

    const dayEntries = courses
      .flatMap((course) =>
        course.slots
          .filter((slot) => slot.weekday === day)
          .map((slot) => ({ course, slot }))
      )
      .sort((a, b) => a.slot.startTime.localeCompare(b.slot.startTime));

    let cardY = gridTop + 88;
    const cardGap = 14;
    const cardPad = 14;

    if (dayEntries.length === 0) {
      ctx.fillStyle = palette.textMuted;
      ctx.font = '400 20px "IBM Plex Sans", system-ui, sans-serif';
      ctx.fillText('Livre', x + 18, cardY + 26);
      return;
    }

    for (const { course, slot } of dayEntries) {
      const cardHeight = hasSaturday ? 148 : 136;
      if (cardY + cardHeight > gridBottom - 16) break;

      const color = palette.series[course.colorIndex % palette.series.length];

      drawRoundedRect(ctx, x + 10, cardY, colWidth - 20, cardHeight, 8);
      ctx.fillStyle = palette.surfaceElevated;
      ctx.fill();
      ctx.strokeStyle = palette.border;
      ctx.lineWidth = 1.5;
      ctx.stroke();

      // Barra lateral colorida
      ctx.fillStyle = color;
      ctx.fillRect(x + 10, cardY + 8, 6, cardHeight - 16);

      const textX = x + 10 + cardPad + 8;
      const textMaxW = colWidth - 48;

      ctx.fillStyle = color;
      ctx.font = '600 18px "IBM Plex Mono", monospace';
      ctx.fillText(`${slot.startTime}–${slot.endTime}`, textX, cardY + 34);

      ctx.fillStyle = palette.text;
      ctx.font = '600 20px "IBM Plex Sans", system-ui, sans-serif';
      ctx.fillText(truncateText(ctx, course.code, textMaxW), textX, cardY + 68);

      ctx.fillStyle = palette.textSecondary;
      ctx.font = '400 17px "IBM Plex Sans", system-ui, sans-serif';
      ctx.fillText(truncateText(ctx, course.name, textMaxW), textX, cardY + 96);

      const locLabel = course.blockNumber ? `Bloco ${course.blockNumber}` : course.location ?? '';
      if (locLabel) {
        ctx.fillStyle = palette.textMuted;
        ctx.font = '500 16px "IBM Plex Mono", monospace';
        ctx.fillText(truncateText(ctx, locLabel, textMaxW), textX, cardY + 122);
      }

      cardY += cardHeight + cardGap;
    }
  });

  // Rodapé discreto
  ctx.fillStyle = palette.textMuted;
  ctx.font = '500 22px "IBM Plex Mono", monospace';
  ctx.fillText('facilita.dev/agenda', padX, footerY);

  const label = 'SIGAA de Bolso';
  const labelW = ctx.measureText(label).width;
  ctx.fillText(label, width - padX - labelW, footerY);

  return canvas.toDataURL('image/png');
}

import type { ScheduleSlot, Shift, Weekday } from './types';

interface TimeRange {
  start: string;
  end: string;
}

/**
 * Grade de horários padrão da UFC no SIGAA.
 * Caso algum campus ou curso utilize blocos de 50 min específicos, ajuste esta tabela central.
 */
export const UFC_SHIFT_TIMES: Record<Shift, Record<number, TimeRange>> = {
  M: {
    1: { start: '08:00', end: '09:00' },
    2: { start: '09:00', end: '10:00' },
    3: { start: '10:00', end: '11:00' },
    4: { start: '11:00', end: '12:00' },
    5: { start: '12:00', end: '13:00' },
    6: { start: '13:00', end: '14:00' },
  },
  T: {
    1: { start: '14:00', end: '15:00' },
    2: { start: '15:00', end: '16:00' },
    3: { start: '16:00', end: '17:00' },
    4: { start: '17:00', end: '18:00' },
    5: { start: '18:00', end: '19:00' },
    6: { start: '19:00', end: '20:00' },
  },
  N: {
    1: { start: '18:00', end: '19:00' },
    2: { start: '19:00', end: '20:00' },
    3: { start: '20:00', end: '21:00' },
    4: { start: '21:00', end: '22:00' },
    5: { start: '22:00', end: '23:00' },
  },
};

const SIGAA_TOKEN_REGEX = /\b([2-7]+)([MTN])([1-6]+)\b/gi;

function toMinutes(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
}

function groupConsecutivePeriods(periods: number[]): number[][] {
  const sorted = [...new Set(periods)].sort((a, b) => a - b);
  const groups: number[][] = [];
  for (const period of sorted) {
    const last = groups[groups.length - 1];
    if (last && period === last[last.length - 1] + 1) {
      last.push(period);
    } else {
      groups.push([period]);
    }
  }
  return groups;
}

/**
 * Decodifica expressões de horário do SIGAA encontradas dentro do PDF do Atestado de Matrícula
 * (ex.: "24M12", "24M12 6T34"). Uso estritamente interno pelo parser do PDF.
 */
export function parseSigaaScheduleExpression(raw: string): ScheduleSlot[] {
  const normalized = raw.toUpperCase();
  const seen = new Set<string>();
  const slots: ScheduleSlot[] = [];

  for (const match of normalized.matchAll(SIGAA_TOKEN_REGEX)) {
    const daysRaw = match[1];
    const shift = match[2] as Shift;
    const periodsRaw = match[3];
    const shiftTable = UFC_SHIFT_TIMES[shift];

    const validPeriods = periodsRaw
      .split('')
      .map(Number)
      .filter((p) => Boolean(shiftTable[p]));

    if (validPeriods.length === 0) continue;

    const periodGroups = groupConsecutivePeriods(validPeriods);

    for (const dayChar of daysRaw) {
      const weekday = Number(dayChar) as Weekday;
      for (const group of periodGroups) {
        const first = shiftTable[group[0]];
        const last = shiftTable[group[group.length - 1]];
        const key = `${weekday}-${shift}-${first.start}-${last.end}`;
        if (seen.has(key)) continue;
        seen.add(key);

        slots.push({
          weekday,
          shift,
          periods: group,
          startTime: first.start,
          endTime: last.end,
          durationMinutes: toMinutes(last.end) - toMinutes(first.start),
        });
      }
    }
  }

  return slots.sort((a, b) => {
    if (a.weekday !== b.weekday) return a.weekday - b.weekday;
    return toMinutes(a.startTime) - toMinutes(b.startTime);
  });
}

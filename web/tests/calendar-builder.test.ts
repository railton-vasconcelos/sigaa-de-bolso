import { describe, expect, it } from 'vitest';
import {
  buildRecurringEvents,
  findFirstOccurrence,
} from '../src/features/agenda/lib/calendar-builder';
import {
  buildGoogleEventPayload,
  computeCalendarSyncDiff,
} from '../src/features/agenda/lib/google-calendar';
import type { CourseSection, SemesterCalendar } from '../src/features/agenda/lib/types';

const SEMESTER: SemesterCalendar = {
  id: '2026.2',
  sourceUrl: 'https://www.ufc.br/calendario-universitario',
  timezone: 'America/Fortaleza',
  verified: true,
  isFallback: false,
  startDate: '2026-08-03', // Segunda-feira
  endDate: '2026-12-05',
  holidays: [
    { date: '2026-09-07', name: 'Independência do Brasil', scope: 'nacional' }, // Segunda
    { date: '2026-10-12', name: 'Nossa Senhora Aparecida', scope: 'nacional' }, // Segunda
    { date: '2026-11-20', name: 'Consciência Negra', scope: 'nacional' }, // Sexta
  ],
};

const COURSES: CourseSection[] = [
  {
    code: 'CK0226',
    name: 'Estrutura de Dados',
    classCode: '01',
    scheduleRaw: '24M12',
    slots: [
      { weekday: 2, shift: 'M', periods: [1, 2], startTime: '08:00', endTime: '10:00', durationMinutes: 120 },
      { weekday: 4, shift: 'M', periods: [1, 2], startTime: '08:00', endTime: '10:00', durationMinutes: 120 },
    ],
    location: 'Bloco 910 - Sala 02',
    blockNumber: '910',
    blocoUrl: 'https://facilita.dev/bloco/?q=910',
    colorIndex: 0,
  },
];

describe('calendar-builder e sync idempotente', () => {
  it('encontra a primeira ocorrência da aula a partir do início do semestre', () => {
    expect(findFirstOccurrence('2026-08-03', 2)).toBe('2026-08-03'); // Segunda
    expect(findFirstOccurrence('2026-08-03', 4)).toBe('2026-08-05'); // Quarta
    expect(findFirstOccurrence('2026-08-03', 7)).toBe('2026-08-08'); // Sábado
  });

  it('corta apenas feriados que caem no mesmo dia da semana da aula', () => {
    const events = buildRecurringEvents(COURSES, SEMESTER);
    expect(events).toHaveLength(2);

    const monday = events.find((e) => e.weekday === 2)!;
    const wednesday = events.find((e) => e.weekday === 4)!;

    expect(monday.excludedDates).toEqual(['2026-09-07', '2026-10-12']);
    expect(wednesday.excludedDates).toEqual([]);
    expect(monday.description).toContain('https://facilita.dev/bloco/?q=910');
  });

  it('computeCalendarSyncDiff cria, atualiza e remove sem tocar em eventos manuais', () => {
    const desired = buildRecurringEvents(COURSES, SEMESTER);
    const unchangedExisting = {
      ...buildGoogleEventPayload(desired[0], SEMESTER.id),
      id: 'evt-monday',
    };
    const outdatedExisting = {
      ...buildGoogleEventPayload(desired[1], SEMESTER.id),
      id: 'evt-wed',
      location: 'Bloco antigo',
    };
    const removedCourseEvent = {
      id: 'evt-dropped',
      summary: 'Cadeira Trancada',
      extendedProperties: {
        private: {
          source: 'sigaa-de-bolso',
          semester: SEMESTER.id,
          key: 'sigaa-de-bolso:2026.2:OLD001:6:14:00',
        },
      },
    };
    const manualUserEvent = {
      id: 'evt-manual',
      summary: 'Aniversário',
    };

    const diff = computeCalendarSyncDiff(
      [unchangedExisting, outdatedExisting, removedCourseEvent, manualUserEvent],
      desired,
      SEMESTER.id
    );

    expect(diff.toCreate).toHaveLength(0);
    expect(diff.toUpdate).toHaveLength(1);
    expect(diff.toUpdate[0].id).toBe('evt-wed');
    expect(diff.toDelete).toEqual(['evt-dropped']);
  });
});

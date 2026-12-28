import { describe, expect, it } from 'vitest';
import calendarioRaw from '../src/data/calendario-ufc.json';
import {
  buildRecurringEvents,
  expandRecessDates,
  findFirstOccurrence,
  formatUntilUtc,
  getActiveExclusionsInWindow,
  getSemesterCalendar,
  makeHolidayExclusionId,
  makeRecessExclusionId,
} from '../src/features/agenda/lib/calendar-builder';
import {
  buildGoogleEventPayload,
  computeCalendarSyncDiff,
} from '../src/features/agenda/lib/google-calendar';
import {
  SemesterCalendarSchema,
  type CourseSection,
  type SemesterCalendar,
} from '../src/features/agenda/lib/types';

const SEMESTER: SemesterCalendar = {
  id: '2026.2',
  sourceUrl: 'https://www.ufc.br/calendario-universitario',
  timezone: 'America/Fortaleza',
  verified: true,
  isFallback: false,
  startDate: '2026-08-10', // Segunda-feira
  endDate: '2026-12-11',
  holidays: [
    { date: '2026-09-07', name: 'Independência do Brasil', scope: 'nacional' }, // Segunda
    { date: '2026-10-12', name: 'Nossa Senhora Aparecida', scope: 'nacional' }, // Segunda
    { date: '2026-11-20', name: 'Consciência Negra', scope: 'nacional' }, // Sexta
  ],
  recesses: [
    {
      startDate: '2026-11-04',
      endDate: '2026-11-06',
      name: 'Encontros Universitários UFC',
      scope: 'ufc',
    },
  ],
};

const COURSES: CourseSection[] = [
  {
    code: 'CB0535',
    name: 'Cálculo Diferencial e Integral II',
    professor: 'Prof Exemplo',
    classCode: '08A',
    scheduleRaw: 'SEG 14:00-16:00 · QUA 14:00-16:00',
    slots: [
      { weekday: 2, startTime: '14:00', endTime: '16:00', durationMinutes: 120 },
      { weekday: 4, startTime: '14:00', endTime: '16:00', durationMinutes: 120 },
    ],
    location: 'Bloco 919 - Sala 05',
    blockNumber: '919',
    blocoUrl: 'https://facilita.dev/bloco/?q=919',
    colorIndex: 0,
  },
];

describe('calendar-builder e calendário UFC', () => {
  it('valida todos os semestres de calendario-ufc.json (incluindo 2027.1 e 2027.2)', () => {
    const ids = calendarioRaw.semesters.map((s) => s.id);
    expect(ids).toEqual(['2026.1', '2026.2', '2027.1', '2027.2']);

    for (const sem of calendarioRaw.semesters) {
      const parsed = SemesterCalendarSchema.parse({
        ...sem,
        sourceUrl: calendarioRaw.sourceUrl,
        timezone: calendarioRaw.timezone,
        isFallback: false,
      });
      expect(parsed.startDate < parsed.endDate).toBe(true);
    }

    const s20271 = getSemesterCalendar('2027.1');
    expect(s20271.startDate).toBe('2027-03-01');
    expect(s20271.endDate).toBe('2027-07-22');

    const s20272 = getSemesterCalendar('2027.2');
    expect(s20272.startDate).toBe('2027-08-09');
    expect(s20272.endDate).toBe('2027-12-22');
  });

  it('converte UNTIL local (UTC-3) para o dia seguinte às 025959Z', () => {
    expect(formatUntilUtc('2026-12-11')).toBe('20261212T025959Z');
    expect(formatUntilUtc('2026-12-31')).toBe('20270101T025959Z');
  });

  it('encontra a primeira ocorrência da aula a partir do início do semestre', () => {
    expect(findFirstOccurrence('2026-08-10', 2)).toBe('2026-08-10'); // Segunda
    expect(findFirstOccurrence('2026-08-10', 4)).toBe('2026-08-12'); // Quarta
    expect(findFirstOccurrence('2026-08-10', 7)).toBe('2026-08-15'); // Sábado
  });

  it('filtra feriados por campus UFC (Fortaleza, Sobral, Quixadá, Russas, Crateús, Itapajé)', () => {
    const quixada = getSemesterCalendar('2026.2', {
      city: 'QUIXADÁ',
      startDate: '2026-08-10',
      endDate: '2026-12-11',
    });
    expect(quixada.verified).toBe(true);
    expect(quixada.holidays.some((h) => h.date === '2026-08-15')).toBe(false); // Fortaleza
    expect(quixada.holidays.some((h) => h.date === '2026-10-27')).toBe(true); // Quixadá
    expect(quixada.holidays.some((h) => h.date === '2026-12-08')).toBe(false); // Sobral

    const sobral = getSemesterCalendar('2026.2', { city: 'SOBRAL' });
    expect(sobral.holidays.some((h) => h.date === '2026-12-08')).toBe(true);
    expect(sobral.holidays.some((h) => h.date === '2026-10-27')).toBe(false);

    const russas = getSemesterCalendar('2026.2', { city: 'RUSSAS' });
    expect(russas.holidays.some((h) => h.date === '2026-11-27')).toBe(true);

    const itapaje = getSemesterCalendar('2026.2', { city: 'ITAPAJÉ' });
    expect(itapaje.holidays.some((h) => h.date === '2026-09-15')).toBe(true);

    const crateus = getSemesterCalendar('2026.1', { city: 'CRATEÚS' });
    expect(crateus.holidays.some((h) => h.date === '2026-04-02')).toBe(true);

    const fortaleza = getSemesterCalendar('2026.2', {
      city: 'FORTALEZA',
      startDate: '2026-08-10',
      endDate: '2026-12-11',
    });
    expect(fortaleza.holidays.some((h) => h.date === '2026-08-15')).toBe(true);
    expect(fortaleza.recesses?.some((r) => r.name.includes('Encontros Universitários'))).toBe(true);
  });

  it('corta feriados e recessos multi-dia no mesmo dia da semana da aula', () => {
    const events = buildRecurringEvents(COURSES, SEMESTER);
    expect(events).toHaveLength(2);

    const monday = events.find((e) => e.weekday === 2)!;
    const wednesday = events.find((e) => e.weekday === 4)!;

    expect(monday.excludedDates).toEqual(['2026-09-07', '2026-10-12']);
    // 2026-11-04 é quarta-feira dentro do recesso 2026-11-04..2026-11-06
    expect(wednesday.excludedDates).toEqual(['2026-11-04']);
    expect(monday.description).toContain('Docente: Prof Exemplo');
    expect(monday.description).toContain('https://facilita.dev/bloco/?q=919');
  });

  it('avança DTSTART em +7 dias quando primeira ocorrência cai em feriado ou recesso e remove de EXDATE', () => {
    const holidayStartSemester: SemesterCalendar = {
      ...SEMESTER,
      startDate: '2026-09-07', // Segunda (feriado Independência)
      endDate: '2026-10-19',
      recesses: [],
    };

    const singleHolidayEvents = buildRecurringEvents(COURSES, holidayStartSemester);
    const mondaySingle = singleHolidayEvents.find((e) => e.weekday === 2)!;
    expect(mondaySingle.startDate).toBe('2026-09-14');
    expect(mondaySingle.excludedDates).not.toContain('2026-09-07');
    expect(mondaySingle.excludedDates).toEqual(['2026-10-12']);

    const recessStartSemester: SemesterCalendar = {
      ...SEMESTER,
      startDate: '2026-09-07',
      endDate: '2026-10-19',
      recesses: [
        {
          startDate: '2026-09-08',
          endDate: '2026-09-17', // Cobre segunda 14/09 e duas quartas: 09/09 e 16/09
          name: 'Recesso estendido',
          scope: 'ufc',
        },
      ],
    };

    const events = buildRecurringEvents(COURSES, recessStartSemester);
    const monday = events.find((e) => e.weekday === 2)!;
    const wednesday = events.find((e) => e.weekday === 4)!;

    expect(monday.startDate).toBe('2026-09-21');
    expect(monday.excludedDates).toEqual(['2026-10-12']);
    expect(wednesday.startDate).toBe('2026-09-23');
    expect(wednesday.excludedDates).toEqual([]);
  });

  it('omite evento quando todo o intervalo da turma cai em recesso/feriado', () => {
    const shortSemester: SemesterCalendar = {
      ...SEMESTER,
      startDate: '2026-11-04',
      endDate: '2026-11-06',
    };
    const wedCourse: CourseSection[] = [
      {
        ...COURSES[0],
        slots: [{ weekday: 4, startTime: '14:00', endTime: '16:00', durationMinutes: 120 }],
      },
    ];
    expect(buildRecurringEvents(wedCourse, shortSemester)).toEqual([]);
  });

  it('permite desmarcar feriados ou recessos individuais sem cortar a aula correspondente', () => {
    const exclusions = getActiveExclusionsInWindow(SEMESTER);
    expect(exclusions.some((e) => e.kind === 'recess')).toBe(true);

    const disabled = new Set<string>([
      makeHolidayExclusionId('2026-09-07', 'nacional'),
      makeRecessExclusionId('2026-11-04', '2026-11-06', 'ufc'),
    ]);

    const events = buildRecurringEvents(COURSES, SEMESTER, { disabledExclusionIds: disabled });
    const monday = events.find((e) => e.weekday === 2)!;
    const wednesday = events.find((e) => e.weekday === 4)!;

    expect(monday.excludedDates).toEqual(['2026-10-12']);
    expect(wednesday.excludedDates).toEqual([]);
  });

  it('expande datas de recesso respeitando a janela do semestre', () => {
    expect(
      expandRecessDates(
        { startDate: '2026-11-04', endDate: '2026-11-06' },
        '2026-11-05',
        '2026-12-11'
      )
    ).toEqual(['2026-11-05', '2026-11-06']);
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

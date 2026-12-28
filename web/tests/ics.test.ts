import { describe, expect, it } from 'vitest';
import { buildRecurringEvents } from '../src/features/agenda/lib/calendar-builder';
import { buildIcsContent } from '../src/features/agenda/lib/ics';
import type { CourseSection, SemesterCalendar } from '../src/features/agenda/lib/types';

const SEMESTER: SemesterCalendar = {
  id: '2026.2',
  sourceUrl: 'https://www.ufc.br/calendario-universitario',
  timezone: 'America/Fortaleza',
  verified: true,
  isFallback: false,
  startDate: '2026-08-10',
  endDate: '2026-12-11',
  holidays: [{ date: '2026-09-07', name: 'Independência', scope: 'nacional' }],
};

const COURSES: CourseSection[] = [
  {
    code: 'CB0535',
    name: 'Algoritmos, Grafos; Avançados',
    professor: 'Prof Exemplo',
    scheduleRaw: 'SEG 08:00-10:00',
    slots: [{ weekday: 2, startTime: '08:00', endTime: '10:00', durationMinutes: 120 }],
    location: 'Bloco 919, Sala 05',
    blockNumber: '919',
    blocoUrl: 'https://facilita.dev/bloco/?q=919',
    colorIndex: 0,
  },
];

describe('buildIcsContent', () => {
  it('gera arquivo RFC 5545 válido com TZID, UNTIL UTC-3, EXDATE, escape, docente e VALARM padrão', () => {
    const events = buildRecurringEvents(COURSES, SEMESTER);
    const ics = buildIcsContent(events, SEMESTER);

    expect(ics).toContain('BEGIN:VCALENDAR\r\n');
    expect(ics).toContain('X-WR-CALNAME:UFC — 2026.2\r\n');
    expect(ics).toContain('X-WR-TIMEZONE:America/Fortaleza\r\n');
    expect(ics).toContain('SUMMARY:Algoritmos\\, Grafos\\; Avançados\r\n');
    expect(ics).toContain('DTSTART;TZID=America/Fortaleza:20260810T080000\r\n');
    expect(ics).toContain('DTEND;TZID=America/Fortaleza:20260810T100000\r\n');
    // 23:59:59 UTC-3 (America/Fortaleza) = dia seguinte 02:59:59Z
    expect(ics).toContain('RRULE:FREQ=WEEKLY;UNTIL=20261212T025959Z\r\n');
    expect(ics).toContain('EXDATE;TZID=America/Fortaleza:20260907T080000\r\n');
    expect(ics).toContain('LOCATION:Bloco 919\\, Sala 05\r\n');
    expect(ics).toContain('Docente: Prof Exemplo');
    expect(ics).toContain('https://facilita.dev/bloco/?q=919');
    expect(ics).toContain('BEGIN:VALARM\r\nTRIGGER:-PT15M\r\nACTION:DISPLAY\r\n');
    expect(ics).toContain('END:VCALENDAR\r\n');
  });

  it('suporta lembrete de 30 min, desativação de VALARM (0 min) e virada de ano em UNTIL noturno', () => {
    const nightCourse: CourseSection[] = [
      {
        ...COURSES[0],
        startDate: '2026-08-10',
        endDate: '2026-12-31',
        scheduleRaw: 'QUI 21:00-22:00',
        slots: [{ weekday: 5, startTime: '21:00', endTime: '22:00', durationMinutes: 60 }],
      },
    ];
    const events = buildRecurringEvents(nightCourse, SEMESTER);

    const ics30 = buildIcsContent(events, SEMESTER, { reminderMinutes: 30 });
    expect(ics30).toContain('RRULE:FREQ=WEEKLY;UNTIL=20270101T025959Z\r\n');
    expect(ics30).toContain('TRIGGER:-PT30M\r\n');

    const icsSilent = buildIcsContent(events, SEMESTER, { reminderMinutes: 0 });
    expect(icsSilent).not.toContain('BEGIN:VALARM');
  });
});

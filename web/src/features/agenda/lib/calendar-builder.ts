import calendarioData from '../../../data/calendario-ufc.json';
import {
  WEEKDAY_LABELS,
  type CourseSection,
  type RecurringClassEvent,
  type SemesterCalendar,
  type Weekday,
} from './types';

function parseIsoDate(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d));
}

function formatIsoDate(date: Date): string {
  const y = date.getUTCFullYear();
  const m = String(date.getUTCMonth() + 1).padStart(2, '0');
  const d = String(date.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

/**
 * Converte o dia da semana do JS (0=Dom..6=Sáb) para o padrão SIGAA (2=Seg..7=Sáb).
 */
export function jsDayToSigaaWeekday(jsDay: number): Weekday | 1 {
  return (jsDay + 1) as Weekday | 1;
}

export interface SemesterCalendarOptions {
  startDate?: string | null;
  endDate?: string | null;
  city?: string | null;
}

function normalizeCity(city: string): string {
  return city
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .trim()
    .toUpperCase();
}

export function getSemesterCalendar(
  semesterId: string | null,
  options: SemesterCalendarOptions = {}
): SemesterCalendar {
  const semesters = calendarioData.semesters;
  const exact = semesterId ? semesters.find((s) => s.id === semesterId) : undefined;
  const selected = exact ?? semesters[semesters.length - 1];

  const hasAtestadoDates = Boolean(options.startDate && options.endDate);
  const startDate = options.startDate || selected.startDate;
  const endDate = options.endDate || selected.endDate;

  const isFortaleza = !options.city || normalizeCity(options.city) === 'FORTALEZA';
  const holidays = selected.holidays
    .filter((h) => isFortaleza || h.scope !== 'fortaleza')
    .map((h) => ({
      date: h.date,
      name: h.name,
      scope: h.scope as SemesterCalendar['holidays'][number]['scope'],
    }));

  return {
    id: exact?.id ?? (semesterId ?? selected.id),
    sourceUrl: calendarioData.sourceUrl,
    timezone: calendarioData.timezone,
    verified: hasAtestadoDates ? true : selected.verified,
    isFallback: !exact && !hasAtestadoDates,
    startDate,
    endDate,
    holidays,
  };
}

export function findFirstOccurrence(startDateIso: string, weekday: Weekday): string {
  const cursor = parseIsoDate(startDateIso);
  for (let offset = 0; offset < 7; offset += 1) {
    if (jsDayToSigaaWeekday(cursor.getUTCDay()) === weekday) {
      return formatIsoDate(cursor);
    }
    cursor.setUTCDate(cursor.getUTCDate() + 1);
  }
  return startDateIso;
}

function buildDescription(course: CourseSection): string {
  const lines: string[] = [];
  const headerParts = [course.code];
  if (course.classCode) headerParts.push(`Turma ${course.classCode}`);
  lines.push(headerParts.join(' · '));

  if (course.professor) {
    lines.push(`Docente: ${course.professor}`);
  }
  if (course.location) {
    lines.push(`Local: ${course.location}`);
  }
  if (course.blocoUrl) {
    lines.push(`Como chegar: ${course.blocoUrl}`);
  }
  lines.push('Gerado por SIGAA de Bolso (facilita.dev/agenda)');
  return lines.join('\n');
}

export function buildRecurringEvents(
  courses: CourseSection[],
  semester: SemesterCalendar
): RecurringClassEvent[] {
  const events: RecurringClassEvent[] = [];

  for (const course of courses) {
    const effectiveStart = course.startDate ?? semester.startDate;
    const effectiveEnd = course.endDate ?? semester.endDate;

    for (const slot of course.slots) {
      const startDate = findFirstOccurrence(effectiveStart, slot.weekday);
      if (startDate > effectiveEnd) continue;

      const excludedDates = semester.holidays
        .filter((holiday) => {
          if (holiday.date < startDate || holiday.date > effectiveEnd) {
            return false;
          }
          const holidayDate = parseIsoDate(holiday.date);
          return jsDayToSigaaWeekday(holidayDate.getUTCDay()) === slot.weekday;
        })
        .map((holiday) => holiday.date)
        .sort();

      const syncKey = `sigaa-de-bolso:${semester.id}:${course.code}:${slot.weekday}:${slot.startTime}`;
      const uid = `${syncKey.replace(/[^a-zA-Z0-9._-]/g, '-')}@facilita.dev`;

      events.push({
        syncKey,
        uid,
        courseCode: course.code,
        courseName: course.name,
        classCode: course.classCode,
        summary: course.name,
        location: course.location,
        description: buildDescription(course),
        weekday: slot.weekday,
        startDate,
        startTime: slot.startTime,
        endTime: slot.endTime,
        untilDate: effectiveEnd,
        excludedDates,
        timezone: semester.timezone,
        colorIndex: course.colorIndex,
        blocoUrl: course.blocoUrl,
      });
    }
  }

  return events.sort((a, b) => {
    if (a.weekday !== b.weekday) return a.weekday - b.weekday;
    if (a.startTime !== b.startTime) return a.startTime.localeCompare(b.startTime);
    return a.courseCode.localeCompare(b.courseCode);
  });
}

export function getActiveHolidaysInWindow(semester: SemesterCalendar) {
  return semester.holidays
    .filter((h) => h.date >= semester.startDate && h.date <= semester.endDate)
    .sort((a, b) => a.date.localeCompare(b.date));
}

export function formatWeekdayShortList(courses: CourseSection['slots']): string {
  const uniqueDays = [...new Set(courses.map((s) => s.weekday))].sort((a, b) => a - b);
  return uniqueDays.map((day) => WEEKDAY_LABELS[day]).join(', ');
}

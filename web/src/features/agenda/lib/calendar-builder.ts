import calendarioData from '../../../data/calendario-ufc.json';
import {
  WEEKDAY_LABELS,
  type CalendarExclusion,
  type CalendarRecess,
  type CourseSection,
  type HolidayScope,
  type RecurringClassEvent,
  type SemesterCalendar,
  type Weekday,
} from './types';

const GLOBAL_SCOPES = new Set<HolidayScope>(['nacional', 'ceara', 'ufc']);

const CAMPUS_BY_CITY: Record<string, HolidayScope> = {
  FORTALEZA: 'fortaleza',
  SOBRAL: 'sobral',
  QUIXADA: 'quixada',
  RUSSAS: 'russas',
  CRATEUS: 'crateus',
  ITAPAJE: 'itapaje',
};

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

export function addDaysIso(isoDate: string, days: number): string {
  const date = parseIsoDate(isoDate);
  date.setUTCDate(date.getUTCDate() + days);
  return formatIsoDate(date);
}

/**
 * Converte o fim do dia local em America/Fortaleza (UTC-3, sem horário de verão)
 * para UTC no formato RFC 5545 (`(untilDate + 1 dia)T025959Z`), evitando cortar
 * aulas noturnas (ex.: 21:00–22:00) no último dia do semestre.
 */
export function formatUntilUtc(isoDate: string): string {
  const nextDay = addDaysIso(isoDate, 1).replace(/-/g, '');
  return `${nextDay}T025959Z`;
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

function resolveCampusScope(city?: string | null): HolidayScope | null {
  if (!city) return 'fortaleza';
  return CAMPUS_BY_CITY[normalizeCity(city)] ?? null;
}

function isScopeActive(scope: HolidayScope, activeCampus: HolidayScope | null): boolean {
  return GLOBAL_SCOPES.has(scope) || (activeCampus !== null && scope === activeCampus);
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

  const activeCampus = resolveCampusScope(options.city);
  const holidays = selected.holidays
    .filter((h) => isScopeActive(h.scope as HolidayScope, activeCampus))
    .map((h) => ({
      date: h.date,
      name: h.name,
      scope: h.scope as HolidayScope,
    }));

  const recesses = (selected.recesses ?? [])
    .filter((r) => isScopeActive(r.scope as HolidayScope, activeCampus))
    .map((r) => ({
      startDate: r.startDate,
      endDate: r.endDate,
      name: r.name,
      scope: r.scope as HolidayScope,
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
    recesses,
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

export function expandRecessDates(
  recess: Pick<CalendarRecess, 'startDate' | 'endDate'>,
  windowStart?: string,
  windowEnd?: string
): string[] {
  const effectiveStart = windowStart && windowStart > recess.startDate ? windowStart : recess.startDate;
  const effectiveEnd = windowEnd && windowEnd < recess.endDate ? windowEnd : recess.endDate;
  if (effectiveStart > effectiveEnd) return [];

  const dates: string[] = [];
  let cursor = effectiveStart;
  while (cursor <= effectiveEnd) {
    dates.push(cursor);
    cursor = addDaysIso(cursor, 1);
  }
  return dates;
}

export function makeHolidayExclusionId(date: string, scope: HolidayScope): string {
  return `holiday:${date}:${scope}`;
}

export function makeRecessExclusionId(
  startDate: string,
  endDate: string,
  scope: HolidayScope
): string {
  return `recess:${startDate}:${endDate}:${scope}`;
}

export function getActiveExclusionsInWindow(semester: SemesterCalendar): CalendarExclusion[] {
  const items: CalendarExclusion[] = [];

  for (const h of semester.holidays) {
    if (h.date < semester.startDate || h.date > semester.endDate) continue;
    items.push({
      id: makeHolidayExclusionId(h.date, h.scope),
      kind: 'holiday',
      startDate: h.date,
      endDate: h.date,
      name: h.name,
      scope: h.scope,
      dates: [h.date],
    });
  }

  for (const r of semester.recesses ?? []) {
    const dates = expandRecessDates(r, semester.startDate, semester.endDate);
    if (dates.length === 0) continue;
    items.push({
      id: makeRecessExclusionId(r.startDate, r.endDate, r.scope),
      kind: 'recess',
      startDate: dates[0],
      endDate: dates[dates.length - 1],
      name: r.name,
      scope: r.scope,
      dates,
    });
  }

  return items.sort((a, b) => {
    if (a.startDate !== b.startDate) return a.startDate.localeCompare(b.startDate);
    if (a.kind !== b.kind) return a.kind.localeCompare(b.kind);
    return a.name.localeCompare(b.name);
  });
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

export interface BuildRecurringEventsOptions {
  disabledExclusionIds?: ReadonlySet<string>;
}

export function buildRecurringEvents(
  courses: CourseSection[],
  semester: SemesterCalendar,
  options: BuildRecurringEventsOptions = {}
): RecurringClassEvent[] {
  const events: RecurringClassEvent[] = [];
  const disabled = options.disabledExclusionIds;

  for (const course of courses) {
    const effectiveStart = course.startDate ?? semester.startDate;
    const effectiveEnd = course.endDate ?? semester.endDate;

    for (const slot of course.slots) {
      const blockedDatesForSlot = new Set<string>();

      for (const holiday of semester.holidays) {
        if (disabled?.has(makeHolidayExclusionId(holiday.date, holiday.scope))) {
          continue;
        }
        if (holiday.date < effectiveStart || holiday.date > effectiveEnd) {
          continue;
        }
        if (jsDayToSigaaWeekday(parseIsoDate(holiday.date).getUTCDay()) === slot.weekday) {
          blockedDatesForSlot.add(holiday.date);
        }
      }

      for (const recess of semester.recesses ?? []) {
        if (disabled?.has(makeRecessExclusionId(recess.startDate, recess.endDate, recess.scope))) {
          continue;
        }
        for (const date of expandRecessDates(recess, effectiveStart, effectiveEnd)) {
          if (jsDayToSigaaWeekday(parseIsoDate(date).getUTCDay()) === slot.weekday) {
            blockedDatesForSlot.add(date);
          }
        }
      }

      let startDate = findFirstOccurrence(effectiveStart, slot.weekday);
      while (startDate <= effectiveEnd && blockedDatesForSlot.has(startDate)) {
        startDate = addDaysIso(startDate, 7);
      }
      if (startDate > effectiveEnd) continue;

      const excludedDates = [...blockedDatesForSlot]
        .filter((date) => date > startDate && date <= effectiveEnd)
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

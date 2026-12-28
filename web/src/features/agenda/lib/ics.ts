import { formatUntilUtc } from './calendar-builder';
import type { RecurringClassEvent, ReminderMinutes, SemesterCalendar } from './types';

function escapeIcsText(value: string): string {
  return value
    .replace(/\\/g, '\\\\')
    .replace(/\r?\n/g, '\\n')
    .replace(/;/g, '\\;')
    .replace(/,/g, '\\,');
}

function formatLocalDateTime(isoDate: string, hhmm: string): string {
  const [y, m, d] = isoDate.split('-');
  const [hh, mm] = hhmm.split(':');
  return `${y}${m}${d}T${hh}${mm}00`;
}

function buildTimezoneBlock(tzid: string): string[] {
  // America/Fortaleza não adota horário de verão (UTC-3 fixo)
  return [
    'BEGIN:VTIMEZONE',
    `TZID:${tzid}`,
    'BEGIN:STANDARD',
    'DTSTART:19700101T000000',
    'TZOFFSETFROM:-0300',
    'TZOFFSETTO:-0300',
    'TZNAME:-03',
    'END:STANDARD',
    'END:VTIMEZONE',
  ];
}

export interface BuildIcsOptions {
  reminderMinutes?: ReminderMinutes;
}

/**
 * Gera conteúdo .ics compatível com RFC 5545 usando datas locais, EXDATE para feriados/recessos da UFC
 * e VALARM opcional.
 */
export function buildIcsContent(
  events: RecurringClassEvent[],
  semester: SemesterCalendar,
  options: BuildIcsOptions = {}
): string {
  const reminderMinutes = options.reminderMinutes ?? 15;
  const dtStamp = new Date().toISOString().replace(/[-:]/g, '').replace(/\.\d{3}/, '');
  const lines: string[] = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//Facilita//SIGAA de Bolso//PT-BR',
    'CALSCALE:GREGORIAN',
    'METHOD:PUBLISH',
    `X-WR-CALNAME:${escapeIcsText(`UFC — ${semester.id}`)}`,
    `X-WR-TIMEZONE:${semester.timezone}`,
    ...buildTimezoneBlock(semester.timezone),
  ];

  for (const event of events) {
    lines.push('BEGIN:VEVENT');
    lines.push(`UID:${event.uid}`);
    lines.push(`DTSTAMP:${dtStamp}`);
    lines.push(`SUMMARY:${escapeIcsText(event.summary)}`);
    lines.push(`DTSTART;TZID=${event.timezone}:${formatLocalDateTime(event.startDate, event.startTime)}`);
    lines.push(`DTEND;TZID=${event.timezone}:${formatLocalDateTime(event.startDate, event.endTime)}`);
    lines.push(`RRULE:FREQ=WEEKLY;UNTIL=${formatUntilUtc(event.untilDate)}`);

    if (event.excludedDates.length > 0) {
      const exdates = event.excludedDates
        .map((date) => formatLocalDateTime(date, event.startTime))
        .join(',');
      lines.push(`EXDATE;TZID=${event.timezone}:${exdates}`);
    }

    if (event.location) {
      lines.push(`LOCATION:${escapeIcsText(event.location)}`);
    }
    lines.push(`DESCRIPTION:${escapeIcsText(event.description)}`);

    if (reminderMinutes > 0) {
      lines.push('BEGIN:VALARM');
      lines.push(`TRIGGER:-PT${reminderMinutes}M`);
      lines.push('ACTION:DISPLAY');
      lines.push(`DESCRIPTION:${escapeIcsText(`Aula em ${reminderMinutes} min: ${event.summary}`)}`);
      lines.push('END:VALARM');
    }

    lines.push('END:VEVENT');
  }

  lines.push('END:VCALENDAR');
  return `${lines.join('\r\n')}\r\n`;
}

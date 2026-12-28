import { formatUntilUtc } from './calendar-builder';
import type { RecurringClassEvent, ReminderMinutes, SemesterCalendar } from './types';

export const GOOGLE_CALENDAR_SCOPE = 'https://www.googleapis.com/auth/calendar.app.created';
const GOOGLE_GSI_SRC = 'https://accounts.google.com/gsi/client';
const GOOGLE_CALENDAR_API = 'https://www.googleapis.com/calendar/v3';
const SYNC_SOURCE_TAG = 'sigaa-de-bolso';
const STORED_CALENDAR_IDS_KEY = 'sigaa-de-bolso:gcal-ids:v1';

class GoogleApiError extends Error {
  readonly status: number;
  readonly reason: string | null;

  constructor(status: number, reason: string | null, message: string) {
    super(message);
    this.name = 'GoogleApiError';
    this.status = status;
    this.reason = reason;
  }
}

function getSafeStorage(): Storage | null {
  try {
    return typeof globalThis.localStorage !== 'undefined' ? globalThis.localStorage : null;
  } catch {
    return null;
  }
}

function readStoredCalendarMap(): Record<string, string> {
  const storage = getSafeStorage();
  if (!storage) return {};
  try {
    const raw = storage.getItem(STORED_CALENDAR_IDS_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' ? (parsed as Record<string, string>) : {};
  } catch {
    return {};
  }
}

function readStoredCalendarId(semesterId: string): string | null {
  const map = readStoredCalendarMap();
  const id = map[semesterId];
  return typeof id === 'string' && id.trim().length > 0 ? id : null;
}

function writeStoredCalendarId(semesterId: string, calendarId: string): void {
  const storage = getSafeStorage();
  if (!storage) return;
  try {
    const map = readStoredCalendarMap();
    map[semesterId] = calendarId;
    storage.setItem(STORED_CALENDAR_IDS_KEY, JSON.stringify(map));
  } catch {
    // Sem localStorage disponível (modo privado restrito), segue sem persistir o ID.
  }
}

function clearStoredCalendarId(semesterId: string): void {
  const storage = getSafeStorage();
  if (!storage) return;
  try {
    const map = readStoredCalendarMap();
    if (!(semesterId in map)) return;
    delete map[semesterId];
    storage.setItem(STORED_CALENDAR_IDS_KEY, JSON.stringify(map));
  } catch {
    // Ignora falha de escrita no storage.
  }
}

/**
 * Mapeamento de `colorIndex` (0..5 dos tokens 02. Instrumento) para `colorId` oficial da Google Calendar API v3:
 * 7=Peacock (teal), 6=Tangerine (laranja), 2=Sage (verde), 5=Banana (amarelo), 11=Tomato (vermelho), 8=Graphite (cinza).
 */
export const GOOGLE_EVENT_COLOR_IDS = ['7', '6', '2', '5', '11', '8'] as const;

export function mapColorIndexToGoogleColorId(colorIndex: number): string {
  const len = GOOGLE_EVENT_COLOR_IDS.length;
  const normalized = ((colorIndex % len) + len) % len;
  return GOOGLE_EVENT_COLOR_IDS[normalized];
}

export interface GoogleEventReminderOverride {
  method: 'popup' | 'email';
  minutes: number;
}

export interface GoogleCalendarEventResource {
  id?: string;
  summary?: string;
  location?: string;
  description?: string;
  colorId?: string;
  start?: { dateTime?: string; timeZone?: string };
  end?: { dateTime?: string; timeZone?: string };
  recurrence?: string[];
  reminders?: {
    useDefault: boolean;
    overrides?: GoogleEventReminderOverride[];
  };
  extendedProperties?: {
    private?: Record<string, string>;
  };
}

export interface GoogleEventPayloadOptions {
  reminderMinutes?: ReminderMinutes;
}

export interface CalendarSyncDiff {
  toCreate: RecurringClassEvent[];
  toUpdate: Array<{ id: string; event: RecurringClassEvent }>;
  toDelete: string[];
}

export interface CalendarSyncResult {
  calendarName: string;
  created: number;
  updated: number;
  deleted: number;
}

interface GoogleTokenResponse {
  access_token?: string;
  error?: string;
  error_description?: string;
}

interface GoogleTokenClient {
  requestAccessToken: (overrideConfig?: { prompt?: string }) => void;
}

interface GoogleAccountsGlobal {
  accounts?: {
    oauth2?: {
      initTokenClient: (config: {
        client_id: string;
        scope: string;
        prompt?: string;
        callback: (response: GoogleTokenResponse) => void;
      }) => GoogleTokenClient;
    };
  };
}

declare global {
  interface Window {
    google?: GoogleAccountsGlobal;
  }
}

function buildLocalIsoDateTime(isoDate: string, hhmm: string): string {
  return `${isoDate}T${hhmm}:00`;
}

function buildRruleAndExdate(event: RecurringClassEvent): string[] {
  const rules = [`RRULE:FREQ=WEEKLY;UNTIL=${formatUntilUtc(event.untilDate)}`];

  if (event.excludedDates.length > 0) {
    const [hh, mm] = event.startTime.split(':');
    const exdates = event.excludedDates
      .map((date) => `${date.replace(/-/g, '')}T${hh}${mm}00`)
      .join(',');
    rules.push(`EXDATE;TZID=${event.timezone}:${exdates}`);
  }
  return rules;
}

export function buildGoogleEventPayload(
  event: RecurringClassEvent,
  semesterId: string,
  options: GoogleEventPayloadOptions = {}
): GoogleCalendarEventResource {
  const reminderMinutes = options.reminderMinutes ?? 15;
  return {
    summary: event.summary,
    location: event.location,
    description: event.description,
    colorId: mapColorIndexToGoogleColorId(event.colorIndex),
    start: {
      dateTime: buildLocalIsoDateTime(event.startDate, event.startTime),
      timeZone: event.timezone,
    },
    end: {
      dateTime: buildLocalIsoDateTime(event.startDate, event.endTime),
      timeZone: event.timezone,
    },
    recurrence: buildRruleAndExdate(event),
    reminders:
      reminderMinutes > 0
        ? {
            useDefault: false,
            overrides: [{ method: 'popup', minutes: reminderMinutes }],
          }
        : {
            useDefault: false,
            overrides: [],
          },
    extendedProperties: {
      private: {
        source: SYNC_SOURCE_TAG,
        semester: semesterId,
        key: event.syncKey,
      },
    },
  };
}

function normalizeReminders(reminders?: GoogleCalendarEventResource['reminders']): string {
  if (!reminders) return '';
  const overrides = [...(reminders.overrides ?? [])]
    .map((o) => `${o.method}:${o.minutes}`)
    .sort()
    .join(',');
  return `${reminders.useDefault ? '1' : '0'}|${overrides}`;
}

function eventNeedsUpdate(
  existing: GoogleCalendarEventResource,
  desired: GoogleCalendarEventResource
): boolean {
  const existingRecurrence = [...(existing.recurrence ?? [])].sort().join('|');
  const desiredRecurrence = [...(desired.recurrence ?? [])].sort().join('|');

  return (
    (existing.summary ?? '') !== (desired.summary ?? '') ||
    (existing.location ?? '') !== (desired.location ?? '') ||
    (existing.description ?? '') !== (desired.description ?? '') ||
    (existing.colorId ?? '') !== (desired.colorId ?? '') ||
    (existing.start?.dateTime ?? '').slice(0, 19) !== (desired.start?.dateTime ?? '').slice(0, 19) ||
    (existing.end?.dateTime ?? '').slice(0, 19) !== (desired.end?.dateTime ?? '').slice(0, 19) ||
    existingRecurrence !== desiredRecurrence ||
    normalizeReminders(existing.reminders) !== normalizeReminders(desired.reminders)
  );
}

/**
 * Calcula o diff idempotente entre os eventos já criados pelo SIGAA de Bolso na agenda
 * e os eventos desejados do semestre atual. Nunca toca em eventos manuais do usuário.
 */
export function computeCalendarSyncDiff(
  existingEvents: GoogleCalendarEventResource[],
  desiredEvents: RecurringClassEvent[],
  semesterId: string,
  options: GoogleEventPayloadOptions = {}
): CalendarSyncDiff {
  const managedByKey = new Map<string, GoogleCalendarEventResource>();
  for (const item of existingEvents) {
    const priv = item.extendedProperties?.private;
    if (!item.id || priv?.source !== SYNC_SOURCE_TAG || priv?.semester !== semesterId || !priv?.key) {
      continue;
    }
    managedByKey.set(priv.key, item);
  }

  const desiredKeys = new Set<string>();
  const toCreate: RecurringClassEvent[] = [];
  const toUpdate: Array<{ id: string; event: RecurringClassEvent }> = [];

  for (const event of desiredEvents) {
    desiredKeys.add(event.syncKey);
    const existing = managedByKey.get(event.syncKey);
    if (!existing?.id) {
      toCreate.push(event);
      continue;
    }
    const desiredPayload = buildGoogleEventPayload(event, semesterId, options);
    if (eventNeedsUpdate(existing, desiredPayload)) {
      toUpdate.push({ id: existing.id, event });
    }
  }

  const toDelete: string[] = [];
  for (const [key, item] of managedByKey.entries()) {
    if (!desiredKeys.has(key) && item.id) {
      toDelete.push(item.id);
    }
  }

  return { toCreate, toUpdate, toDelete };
}

let gsiLoadPromise: Promise<void> | null = null;

function loadGoogleIdentityScript(): Promise<void> {
  if (window.google?.accounts?.oauth2) {
    return Promise.resolve();
  }
  if (gsiLoadPromise) {
    return gsiLoadPromise;
  }

  gsiLoadPromise = new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = GOOGLE_GSI_SRC;
    script.async = true;
    script.defer = true;
    script.onload = () => resolve();
    script.onerror = () => {
      gsiLoadPromise = null;
      reject(new Error('Não foi possível carregar o login do Google. Verifique sua conexão e tente novamente.'));
    };
    document.head.appendChild(script);
  });

  return gsiLoadPromise;
}

export async function requestGoogleAccessToken(clientId: string): Promise<string> {
  await loadGoogleIdentityScript();

  return new Promise((resolve, reject) => {
    const oauth2 = window.google?.accounts?.oauth2;
    if (!oauth2) {
      reject(new Error('Serviço de login do Google indisponível neste navegador.'));
      return;
    }

    const tokenClient = oauth2.initTokenClient({
      client_id: clientId,
      scope: GOOGLE_CALENDAR_SCOPE,
      prompt: 'select_account',
      callback: (response) => {
        if (response.error || !response.access_token) {
          reject(
            new Error(
              response.error_description ||
                'Autorização cancelada ou recusada no Google. Você ainda pode baixar o arquivo .ics.'
            )
          );
          return;
        }
        resolve(response.access_token);
      },
    });

    tokenClient.requestAccessToken({ prompt: 'select_account' });
  });
}

async function googleFetch<T>(accessToken: string, path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${GOOGLE_CALENDAR_API}${path}`, {
    ...init,
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
  });

  if (!response.ok) {
    let reason: string | null = null;
    try {
      const text = await response.text();
      if (text) {
        const parsed = JSON.parse(text) as {
          error?: { errors?: Array<{ reason?: string }>; status?: string };
        };
        const rawReason = parsed?.error?.errors?.[0]?.reason ?? parsed?.error?.status;
        if (typeof rawReason === 'string' && rawReason.trim().length > 0) {
          reason = rawReason.trim();
        }
      }
    } catch {
      reason = null;
    }

    let message: string;
    if (response.status === 403 && reason === 'accessNotConfigured') {
      message =
        'A Google Calendar API não está ativada no projeto OAuth configurado. Você ainda pode baixar o arquivo .ics.';
    } else if (response.status === 403) {
      message = `Permissão recusada pelo Google Agenda (HTTP 403${reason ? ` · ${reason}` : ''}). Autorize novamente ou baixe o arquivo .ics.`;
    } else {
      message = `Falha ao comunicar com o Google Agenda (HTTP ${response.status}${reason ? ` · ${reason}` : ''}). Tente novamente ou baixe o arquivo .ics.`;
    }

    throw new GoogleApiError(response.status, reason, message);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return response.json() as Promise<T>;
}

async function findOrCreateSemesterCalendar(
  accessToken: string,
  semester: SemesterCalendar
): Promise<{ id: string; summary: string }> {
  const calendarName = `UFC — ${semester.id}`;
  const storedId = readStoredCalendarId(semester.id);

  if (storedId) {
    try {
      const existing = await googleFetch<{ id: string; summary?: string }>(
        accessToken,
        `/calendars/${encodeURIComponent(storedId)}`
      );
      return { id: existing.id, summary: existing.summary || calendarName };
    } catch (err) {
      const shouldRecreate =
        err instanceof GoogleApiError &&
        (err.status === 404 ||
          err.status === 410 ||
          (err.status === 403 && err.reason !== 'accessNotConfigured'));
      if (!shouldRecreate) {
        throw err;
      }
      clearStoredCalendarId(semester.id);
    }
  }

  const created = await googleFetch<{ id: string; summary: string }>(accessToken, '/calendars', {
    method: 'POST',
    body: JSON.stringify({
      summary: calendarName,
      description: `Grade horária gerada pelo SIGAA de Bolso (facilita.dev/agenda) com feriados da UFC removidos automaticamente.`,
      timeZone: semester.timezone,
    }),
  });

  writeStoredCalendarId(semester.id, created.id);
  return { id: created.id, summary: created.summary };
}

export async function syncEventsToGoogleCalendar(
  accessToken: string,
  semester: SemesterCalendar,
  events: RecurringClassEvent[],
  options: GoogleEventPayloadOptions = {}
): Promise<CalendarSyncResult> {
  const calendar = await findOrCreateSemesterCalendar(accessToken, semester);
  const encodedCalId = encodeURIComponent(calendar.id);

  const existingRes = await googleFetch<{ items?: GoogleCalendarEventResource[] }>(
    accessToken,
    `/calendars/${encodedCalId}/events?privateExtendedProperty=${encodeURIComponent(
      `source=${SYNC_SOURCE_TAG}`
    )}&maxResults=250`
  );

  const diff = computeCalendarSyncDiff(existingRes.items ?? [], events, semester.id, options);

  for (const event of diff.toCreate) {
    await googleFetch(accessToken, `/calendars/${encodedCalId}/events`, {
      method: 'POST',
      body: JSON.stringify(buildGoogleEventPayload(event, semester.id, options)),
    });
  }

  for (const { id, event } of diff.toUpdate) {
    await googleFetch(accessToken, `/calendars/${encodedCalId}/events/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: JSON.stringify(buildGoogleEventPayload(event, semester.id, options)),
    });
  }

  for (const id of diff.toDelete) {
    await googleFetch(accessToken, `/calendars/${encodedCalId}/events/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    });
  }

  return {
    calendarName: calendar.summary,
    created: diff.toCreate.length,
    updated: diff.toUpdate.length,
    deleted: diff.toDelete.length,
  };
}

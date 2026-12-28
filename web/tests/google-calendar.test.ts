import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  buildGoogleEventPayload,
  computeCalendarSyncDiff,
  GOOGLE_EVENT_COLOR_IDS,
  mapColorIndexToGoogleColorId,
  syncEventsToGoogleCalendar,
} from '../src/features/agenda/lib/google-calendar';
import type { RecurringClassEvent, SemesterCalendar } from '../src/features/agenda/lib/types';

const SEMESTER: SemesterCalendar = {
  id: '2026.2',
  sourceUrl: 'https://www.ufc.br/calendario-universitario',
  timezone: 'America/Fortaleza',
  verified: true,
  isFallback: false,
  startDate: '2026-08-10',
  endDate: '2026-12-11',
  holidays: [],
  recesses: [],
};

const NIGHT_EVENT: RecurringClassEvent = {
  syncKey: 'sigaa-de-bolso:2026.2:CB0535:6:21:00',
  uid: 'sigaa-de-bolso-2026.2-CB0535-6-21-00@facilita.dev',
  courseCode: 'CB0535',
  courseName: 'Cálculo Noturno',
  classCode: '02N',
  summary: 'Cálculo Noturno',
  location: 'Bloco 919 - Sala 05',
  description: 'CB0535 · Turma 02N',
  weekday: 6,
  startDate: '2026-08-14',
  startTime: '21:00',
  endTime: '22:00',
  untilDate: '2026-12-11',
  excludedDates: ['2026-11-20'],
  timezone: 'America/Fortaleza',
  colorIndex: 1,
  blocoUrl: 'https://facilita.dev/bloco/?q=919',
};

function createMemoryStorage(): Storage {
  const store = new Map<string, string>();
  return {
    get length() {
      return store.size;
    },
    clear() {
      store.clear();
    },
    getItem(key: string) {
      return store.get(key) ?? null;
    },
    key(index: number) {
      return [...store.keys()][index] ?? null;
    },
    removeItem(key: string) {
      store.delete(key);
    },
    setItem(key: string, value: string) {
      store.set(key, value);
    },
  };
}

describe('google-calendar', () => {
  beforeEach(() => {
    vi.stubGlobal('localStorage', createMemoryStorage());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('mapeia colorIndex (0..5) para colorIds válidos do Google Calendar', () => {
    expect(GOOGLE_EVENT_COLOR_IDS).toHaveLength(6);
    expect(mapColorIndexToGoogleColorId(0)).toBe('7');
    expect(mapColorIndexToGoogleColorId(1)).toBe('6');
    expect(mapColorIndexToGoogleColorId(2)).toBe('2');
    expect(mapColorIndexToGoogleColorId(3)).toBe('5');
    expect(mapColorIndexToGoogleColorId(4)).toBe('11');
    expect(mapColorIndexToGoogleColorId(5)).toBe('8');
    expect(mapColorIndexToGoogleColorId(6)).toBe('7');
  });

  it('gera UNTIL em (untilDate + 1 dia)T025959Z para não cortar aulas noturnas em UTC-3', () => {
    const payload = buildGoogleEventPayload(NIGHT_EVENT, SEMESTER.id);
    expect(payload.recurrence).toEqual([
      'RRULE:FREQ=WEEKLY;UNTIL=20261212T025959Z',
      'EXDATE;TZID=America/Fortaleza:20261120T210000',
    ]);
    expect(payload.colorId).toBe('6');
    expect(payload.reminders).toEqual({
      useDefault: false,
      overrides: [{ method: 'popup', minutes: 15 }],
    });
  });

  it('configura reminders para 0 min (sem aviso) e 30 min e detecta alteração no diff', () => {
    const existing15 = {
      ...buildGoogleEventPayload(NIGHT_EVENT, SEMESTER.id, { reminderMinutes: 15 }),
      id: 'evt-1',
    };

    const diffSame = computeCalendarSyncDiff([existing15], [NIGHT_EVENT], SEMESTER.id, {
      reminderMinutes: 15,
    });
    expect(diffSame.toCreate).toHaveLength(0);
    expect(diffSame.toUpdate).toHaveLength(0);
    expect(diffSame.toDelete).toHaveLength(0);

    const diffChangedReminder = computeCalendarSyncDiff([existing15], [NIGHT_EVENT], SEMESTER.id, {
      reminderMinutes: 30,
    });
    expect(diffChangedReminder.toUpdate).toHaveLength(1);

    const silentPayload = buildGoogleEventPayload(NIGHT_EVENT, SEMESTER.id, { reminderMinutes: 0 });
    expect(silentPayload.reminders).toEqual({
      useDefault: false,
      overrides: [],
    });

    const diffChangedColor = computeCalendarSyncDiff(
      [{ ...existing15, colorId: '7' }],
      [NIGHT_EVENT],
      SEMESTER.id,
      { reminderMinutes: 15 }
    );
    expect(diffChangedColor.toUpdate).toHaveLength(1);
  });

  it('syncEventsToGoogleCalendar cria agenda dedicada sem chamar calendarList e salva calendarId local', async () => {
    const calls: Array<{ url: string; method: string; body?: string }> = [];

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      calls.push({ url, method, body: typeof init?.body === 'string' ? init.body : undefined });

      if (url.endsWith('/calendars') && method === 'POST') {
        return new Response(JSON.stringify({ id: 'cal-ufc-2026-2', summary: 'UFC — 2026.2' }), {
          status: 200,
        });
      }
      if (url.includes('/calendars/cal-ufc-2026-2/events?')) {
        return new Response(
          JSON.stringify({
            items: [
              {
                id: 'evt-old',
                summary: 'Turma removida',
                extendedProperties: {
                  private: {
                    source: 'sigaa-de-bolso',
                    semester: '2026.2',
                    key: 'sigaa-de-bolso:2026.2:OLD001:2:08:00',
                  },
                },
              },
              {
                id: 'evt-manual',
                summary: 'Compromisso pessoal',
              },
            ],
          }),
          { status: 200 }
        );
      }
      if (method === 'DELETE') {
        return new Response(null, { status: 204 });
      }
      return new Response(JSON.stringify({ id: 'evt-created' }), { status: 200 });
    });

    vi.stubGlobal('fetch', fetchMock);

    const result = await syncEventsToGoogleCalendar('token-teste', SEMESTER, [NIGHT_EVENT], {
      reminderMinutes: 30,
    });

    expect(result).toEqual({
      calendarName: 'UFC — 2026.2',
      created: 1,
      updated: 0,
      deleted: 1,
    });
    expect(calls.some((c) => c.url.includes('/calendarList'))).toBe(false);
    expect(JSON.parse(globalThis.localStorage.getItem('sigaa-de-bolso:gcal-ids:v1')!)).toEqual({
      '2026.2': 'cal-ufc-2026-2',
    });

    const postEvent = calls.find(
      (c) => c.url.endsWith('/calendars/cal-ufc-2026-2/events') && c.method === 'POST'
    );
    expect(postEvent).toBeDefined();
    const body = JSON.parse(postEvent!.body!);
    expect(body.colorId).toBe('6');
    expect(body.reminders).toEqual({
      useDefault: false,
      overrides: [{ method: 'popup', minutes: 30 }],
    });
    expect(body.recurrence[0]).toBe('RRULE:FREQ=WEEKLY;UNTIL=20261212T025959Z');

    const deleteCall = calls.find((c) => c.method === 'DELETE');
    expect(deleteCall?.url).toContain('/events/evt-old');
    expect(calls.some((c) => c.url.includes('evt-manual'))).toBe(false);
  });

  it('reutiliza calendarId salvo no localStorage sem recriar agenda', async () => {
    globalThis.localStorage.setItem(
      'sigaa-de-bolso:gcal-ids:v1',
      JSON.stringify({ '2026.2': 'cal-existente' })
    );
    const calls: Array<{ url: string; method: string }> = [];

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      calls.push({ url, method });

      if (url.endsWith('/calendars/cal-existente') && method === 'GET') {
        return new Response(JSON.stringify({ id: 'cal-existente', summary: 'UFC — 2026.2' }), {
          status: 200,
        });
      }
      if (url.includes('/calendars/cal-existente/events?')) {
        return new Response(JSON.stringify({ items: [] }), { status: 200 });
      }
      return new Response(JSON.stringify({ id: 'evt-new' }), { status: 200 });
    });

    vi.stubGlobal('fetch', fetchMock);

    const result = await syncEventsToGoogleCalendar('token-teste', SEMESTER, [NIGHT_EVENT]);
    expect(result).toEqual({ calendarName: 'UFC — 2026.2', created: 1, updated: 0, deleted: 0 });
    expect(calls.some((c) => c.url.includes('/calendarList'))).toBe(false);
    expect(calls.some((c) => c.url.endsWith('/calendars') && c.method === 'POST')).toBe(false);
    expect(calls.some((c) => c.url.endsWith('/calendars/cal-existente') && c.method === 'GET')).toBe(
      true
    );
  });

  it('recria agenda e atualiza localStorage quando calendarId antigo retorna 404 ou 403', async () => {
    globalThis.localStorage.setItem(
      'sigaa-de-bolso:gcal-ids:v1',
      JSON.stringify({ '2026.2': 'cal-apagada' })
    );

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url.endsWith('/calendars/cal-apagada') && method === 'GET') {
        return new Response(
          JSON.stringify({ error: { errors: [{ reason: 'notFound' }] } }),
          { status: 404 }
        );
      }
      if (url.endsWith('/calendars') && method === 'POST') {
        return new Response(JSON.stringify({ id: 'cal-nova', summary: 'UFC — 2026.2' }), {
          status: 200,
        });
      }
      if (url.includes('/calendars/cal-nova/events?')) {
        return new Response(JSON.stringify({ items: [] }), { status: 200 });
      }
      return new Response(JSON.stringify({ id: 'evt-new' }), { status: 200 });
    });

    vi.stubGlobal('fetch', fetchMock);

    const result = await syncEventsToGoogleCalendar('token-teste', SEMESTER, [NIGHT_EVENT]);
    expect(result).toEqual({ calendarName: 'UFC — 2026.2', created: 1, updated: 0, deleted: 0 });
    expect(JSON.parse(globalThis.localStorage.getItem('sigaa-de-bolso:gcal-ids:v1')!)).toEqual({
      '2026.2': 'cal-nova',
    });
  });
});

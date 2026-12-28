import { z } from 'zod';

export const WeekdaySchema = z.union([
  z.literal(2),
  z.literal(3),
  z.literal(4),
  z.literal(5),
  z.literal(6),
  z.literal(7),
]);
export type Weekday = z.infer<typeof WeekdaySchema>;

export const ScheduleSlotSchema = z.object({
  weekday: WeekdaySchema,
  startTime: z.string().regex(/^\d{2}:\d{2}$/),
  endTime: z.string().regex(/^\d{2}:\d{2}$/),
  durationMinutes: z.number().int().positive(),
});
export type ScheduleSlot = z.infer<typeof ScheduleSlotSchema>;

export const CourseSectionSchema = z.object({
  code: z.string().min(1),
  name: z.string().min(1),
  professor: z.string().optional(),
  classCode: z.string().optional(),
  status: z.string().optional(),
  startDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).optional(),
  endDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).optional(),
  scheduleRaw: z.string().min(1),
  slots: z.array(ScheduleSlotSchema).min(1),
  location: z.string().optional(),
  blockNumber: z.string().nullable(),
  blocoUrl: z.string().url().nullable(),
  colorIndex: z.number().int().min(0).max(5),
});
export type CourseSection = z.infer<typeof CourseSectionSchema>;

export const ParsedAtestadoSchema = z.object({
  semesterId: z.string().regex(/^\d{4}\.[12]$/).nullable(),
  city: z.string().nullable().default(null),
  startDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).nullable().default(null),
  endDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).nullable().default(null),
  courses: z.array(CourseSectionSchema).min(1),
});
export type ParsedAtestado = z.infer<typeof ParsedAtestadoSchema>;

export const HolidayScopeSchema = z.enum([
  'nacional',
  'ceara',
  'ufc',
  'fortaleza',
  'sobral',
  'quixada',
  'russas',
  'crateus',
  'itapaje',
]);
export type HolidayScope = z.infer<typeof HolidayScopeSchema>;

export const CalendarHolidaySchema = z.object({
  date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  name: z.string().min(1),
  scope: HolidayScopeSchema,
});
export type CalendarHoliday = z.infer<typeof CalendarHolidaySchema>;

export const CalendarRecessSchema = z.object({
  startDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  endDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  name: z.string().min(1),
  scope: HolidayScopeSchema,
});
export type CalendarRecess = z.infer<typeof CalendarRecessSchema>;

export const SemesterCalendarSchema = z.object({
  id: z.string().regex(/^\d{4}\.[12]$/),
  sourceUrl: z.string().url(),
  timezone: z.string().min(1),
  verified: z.boolean(),
  isFallback: z.boolean().default(false),
  startDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  endDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  holidays: z.array(CalendarHolidaySchema),
  recesses: z.array(CalendarRecessSchema).optional(),
});
export type SemesterCalendar = z.infer<typeof SemesterCalendarSchema>;

export const REMINDER_OPTIONS = [0, 15, 30] as const;
export type ReminderMinutes = (typeof REMINDER_OPTIONS)[number];

export interface CalendarExclusion {
  id: string;
  kind: 'holiday' | 'recess';
  startDate: string;
  endDate: string;
  name: string;
  scope: HolidayScope;
  dates: string[];
}

export interface RecurringClassEvent {
  syncKey: string;
  uid: string;
  courseCode: string;
  courseName: string;
  classCode?: string;
  summary: string;
  location?: string;
  description: string;
  weekday: Weekday;
  startDate: string; // YYYY-MM-DD (primeira ocorrência no semestre/turma)
  startTime: string; // HH:mm
  endTime: string; // HH:mm
  untilDate: string; // YYYY-MM-DD (último dia letivo da turma)
  excludedDates: string[]; // YYYY-MM-DD (feriados/recessos que caem neste dia da semana)
  timezone: string;
  colorIndex: number;
  blocoUrl: string | null;
}

export const WEEKDAY_LABELS: Record<Weekday, string> = {
  2: 'Segunda',
  3: 'Terça',
  4: 'Quarta',
  5: 'Quinta',
  6: 'Sexta',
  7: 'Sábado',
};

export const WEEKDAY_SHORT: Record<Weekday, string> = {
  2: 'Seg',
  3: 'Ter',
  4: 'Qua',
  5: 'Qui',
  6: 'Sex',
  7: 'Sáb',
};

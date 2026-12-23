import { describe, expect, it } from 'vitest';
import { parseSigaaScheduleExpression } from '../src/features/agenda/lib/sigaa-schedule';

describe('parseSigaaScheduleExpression', () => {
  it('agrupa períodos consecutivos e separa múltiplos dias (24M12)', () => {
    const slots = parseSigaaScheduleExpression('24M12');
    expect(slots).toHaveLength(2);
    expect(slots[0]).toEqual({
      weekday: 2,
      shift: 'M',
      periods: [1, 2],
      startTime: '08:00',
      endTime: '10:00',
      durationMinutes: 120,
    });
    expect(slots[1]).toEqual({
      weekday: 4,
      shift: 'M',
      periods: [1, 2],
      startTime: '08:00',
      endTime: '10:00',
      durationMinutes: 120,
    });
  });

  it('suporta expressões compostas com turnos diferentes (24M12 6T34)', () => {
    const slots = parseSigaaScheduleExpression('24M12 6T34');
    expect(slots).toHaveLength(3);
    expect(slots[2]).toMatchObject({
      weekday: 6,
      shift: 'T',
      startTime: '16:00',
      endTime: '18:00',
      durationMinutes: 120,
    });
  });

  it('suporta turno noturno e remove duplicatas', () => {
    const slots = parseSigaaScheduleExpression('35N12 35N12');
    expect(slots).toHaveLength(2);
    expect(slots[0]).toMatchObject({
      weekday: 3,
      shift: 'N',
      startTime: '18:00',
      endTime: '20:00',
    });
  });

  it('separa períodos não consecutivos no mesmo dia', () => {
    const slots = parseSigaaScheduleExpression('2M13');
    expect(slots).toHaveLength(2);
    expect(slots[0].startTime).toBe('08:00');
    expect(slots[0].endTime).toBe('09:00');
    expect(slots[1].startTime).toBe('10:00');
    expect(slots[1].endTime).toBe('11:00');
  });

  it('retorna lista vazia para expressão inválida', () => {
    expect(parseSigaaScheduleExpression('ABC 1X9')).toEqual([]);
  });
});

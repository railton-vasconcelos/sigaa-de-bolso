import { describe, expect, it } from 'vitest';
import {
  calculateAttendanceAllowance,
  calculateNeededGrade,
} from '../src/features/agenda/lib/ufc-rules';

describe('ufc-rules', () => {
  describe('calculateAttendanceAllowance', () => {
    it('calcula folga em horas e dias inteiros de aula (64h, 2h/encontro)', () => {
      const ok = calculateAttendanceAllowance(64, 2, 4);
      expect(ok.maxAbsencesHours).toBe(16);
      expect(ok.remainingHours).toBe(12);
      expect(ok.remainingMeetings).toBe(6);
      expect(ok.status).toBe('ok');

      const warn = calculateAttendanceAllowance(64, 2, 8);
      expect(warn.status).toBe('warn');
      expect(warn.remainingMeetings).toBe(4);

      const danger = calculateAttendanceAllowance(64, 2, 14);
      expect(danger.status).toBe('danger');
      expect(danger.remainingHours).toBe(2);
      expect(danger.remainingMeetings).toBe(1);
    });
  });

  describe('calculateNeededGrade', () => {
    it('calcula nota necessária na próxima prova para média 7,0', () => {
      const res = calculateNeededGrade([6.0], 2);
      expect(res.situation).toBe('em_curso');
      expect(res.neededForDirect).toBe(8.0);
    });

    it('aprova direto quando média >= 7,0', () => {
      const res = calculateNeededGrade([7.5, 6.5], 2);
      expect(res.situation).toBe('aprovado');
      expect(res.neededForDirect).toBe(0);
    });

    it('aplica regra de AF da UFC ((média + AF)/2 >= 5,0 com piso 4,0)', () => {
      const res = calculateNeededGrade([5.0, 5.0], 2);
      expect(res.situation).toBe('final');
      expect(res.neededForFinal).toBe(5.0);

      const piso = calculateNeededGrade([6.5, 6.5], 2);
      expect(piso.situation).toBe('final');
      expect(piso.neededForFinal).toBe(4.0);
    });

    it('marca reprovado quando média final < 4,0', () => {
      const res = calculateNeededGrade([3.0, 4.0], 2);
      expect(res.situation).toBe('reprovado');
    });
  });
});

export type TrafficLightStatus = 'ok' | 'warn' | 'danger';

export interface AttendanceAllowance {
  maxAbsencesHours: number;
  remainingHours: number;
  remainingMeetings: number;
  usedRatio: number;
  status: TrafficLightStatus;
}

export interface NeededGradeResult {
  situation: 'aprovado' | 'em_curso' | 'final' | 'reprovado';
  currentAverage: number;
  neededForDirect: number | null;
  neededForFinal: number | null;
}

const UFC_MAX_ABSENCE_RATIO = 0.25;
const UFC_DIRECT_APPROVAL = 7.0;
const UFC_FINAL_ELIGIBILITY_MIN = 4.0;
const UFC_FINAL_TARGET_AVERAGE = 5.0;
const UFC_FINAL_MIN_SCORE = 4.0;

function round1(value: number): number {
  return Math.round(value * 10) / 10;
}

/**
 * Calcula a folga de faltas no padrão da UFC (limite de 25% da carga horária).
 * Retorna tanto em horas quanto em dias/encontros inteiros de aula.
 * Pensado para reaproveitamento direto na Fase 2 (APK Android).
 */
export function calculateAttendanceAllowance(
  workloadHours: number,
  hoursPerMeeting: number,
  currentAbsencesHours: number
): AttendanceAllowance {
  if (workloadHours <= 0 || hoursPerMeeting <= 0) {
    throw new Error('Carga horária e horas por encontro precisam ser maiores que zero.');
  }

  const maxAbsencesHours = workloadHours * UFC_MAX_ABSENCE_RATIO;
  const clampedAbsences = Math.max(0, currentAbsencesHours);
  const remainingHours = Math.max(0, maxAbsencesHours - clampedAbsences);
  const remainingMeetings = Math.floor(remainingHours / hoursPerMeeting);
  const usedRatio = maxAbsencesHours > 0 ? clampedAbsences / maxAbsencesHours : 1;

  let status: TrafficLightStatus = 'ok';
  if (usedRatio >= 0.8) {
    status = 'danger';
  } else if (usedRatio >= 0.5) {
    status = 'warn';
  }

  return {
    maxAbsencesHours,
    remainingHours,
    remainingMeetings,
    usedRatio: Math.min(usedRatio, 1),
    status,
  };
}

/**
 * Calcula a nota necessária no padrão UFC:
 * - Média >= 7,0: aprovado direto.
 * - 4,0 <= Média < 7,0: Avaliação Final (AF), precisa de (média + AF) / 2 >= 5,0 com AF >= 4,0.
 * - Média < 4,0: reprovado por média.
 */
export function calculateNeededGrade(
  currentGrades: number[],
  totalEvaluations: number
): NeededGradeResult {
  if (totalEvaluations <= 0 || !Number.isInteger(totalEvaluations)) {
    throw new Error('O total de avaliações precisa ser um número inteiro positivo.');
  }
  if (currentGrades.length > totalEvaluations) {
    throw new Error('O número de notas lançadas não pode ser maior que o total de avaliações.');
  }

  const sum = currentGrades.reduce((acc, grade) => acc + grade, 0);
  const remainingEvaluations = totalEvaluations - currentGrades.length;
  const currentAverage = currentGrades.length > 0 ? round1(sum / currentGrades.length) : 0;

  if (remainingEvaluations > 0) {
    const neededTotal = UFC_DIRECT_APPROVAL * totalEvaluations;
    const neededPerRemaining = (neededTotal - sum) / remainingEvaluations;
    return {
      situation: neededPerRemaining <= 0 ? 'aprovado' : 'em_curso',
      currentAverage,
      neededForDirect: Math.max(0, round1(neededPerRemaining)),
      neededForFinal: null,
    };
  }

  if (currentAverage >= UFC_DIRECT_APPROVAL) {
    return {
      situation: 'aprovado',
      currentAverage,
      neededForDirect: 0,
      neededForFinal: null,
    };
  }

  if (currentAverage < UFC_FINAL_ELIGIBILITY_MIN) {
    return {
      situation: 'reprovado',
      currentAverage,
      neededForDirect: null,
      neededForFinal: null,
    };
  }

  const requiredAf = Math.max(
    UFC_FINAL_MIN_SCORE,
    UFC_FINAL_TARGET_AVERAGE * 2 - currentAverage
  );

  return {
    situation: 'final',
    currentAverage,
    neededForDirect: null,
    neededForFinal: round1(requiredAf),
  };
}

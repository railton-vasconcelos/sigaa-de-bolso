package dev.facilita.sigaadebolso.domain.rules

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

enum class TrafficLightStatus {
    OK,
    WARN,
    DANGER,
}

data class AttendanceAllowance(
    val maxAbsencesHours: Double,
    val remainingHours: Double,
    val remainingMeetings: Int,
    val usedRatio: Double,
    val status: TrafficLightStatus,
)

enum class GradeSituation {
    APROVADO,
    EM_CURSO,
    FINAL,
    REPROVADO,
}

data class NeededGradeResult(
    val situation: GradeSituation,
    val currentAverage: Double,
    val neededForDirect: Double?,
    val neededForFinal: Double?,
)

/**
 * Regras acadêmicas oficiais da UFC (paridade 1:1 com web/src/features/agenda/lib/ufc-rules.ts).
 */
object UfcRules {
    private const val UFC_MAX_ABSENCE_RATIO = 0.25
    private const val UFC_DIRECT_APPROVAL = 7.0
    private const val UFC_FINAL_ELIGIBILITY_MIN = 4.0
    private const val UFC_FINAL_TARGET_AVERAGE = 5.0
    private const val UFC_FINAL_MIN_SCORE = 4.0

    private fun round1(value: Double): Double = round(value * 10.0) / 10.0

    /**
     * Calcula a folga de faltas no padrão da UFC (limite de 25% da carga horária),
     * retornando tanto em horas quanto em dias/encontros inteiros de aula.
     */
    fun calculateAttendanceAllowance(
        workloadHours: Double,
        hoursPerMeeting: Double,
        currentAbsencesHours: Double,
    ): AttendanceAllowance {
        require(workloadHours > 0 && hoursPerMeeting > 0) {
            "Carga horária e horas por encontro precisam ser maiores que zero."
        }

        val maxAbsencesHours = workloadHours * UFC_MAX_ABSENCE_RATIO
        val clampedAbsences = max(0.0, currentAbsencesHours)
        val remainingHours = max(0.0, maxAbsencesHours - clampedAbsences)
        val remainingMeetings = floor(remainingHours / hoursPerMeeting).toInt()
        val usedRatio = if (maxAbsencesHours > 0) clampedAbsences / maxAbsencesHours else 1.0

        val status = when {
            usedRatio >= 0.8 -> TrafficLightStatus.DANGER
            usedRatio >= 0.5 -> TrafficLightStatus.WARN
            else -> TrafficLightStatus.OK
        }

        return AttendanceAllowance(
            maxAbsencesHours = maxAbsencesHours,
            remainingHours = remainingHours,
            remainingMeetings = remainingMeetings,
            usedRatio = min(usedRatio, 1.0),
            status = status,
        )
    }

    /**
     * Calcula a nota necessária no padrão UFC:
     * - Média >= 7,0: aprovado direto.
     * - 4,0 <= Média < 7,0: Avaliação Final (AF), precisa de (média + AF) / 2 >= 5,0 com AF >= 4,0.
     * - Média < 4,0: reprovado por média.
     */
    fun calculateNeededGrade(
        currentGrades: List<Double>,
        totalEvaluations: Int,
    ): NeededGradeResult {
        require(totalEvaluations > 0) {
            "O total de avaliações precisa ser um número inteiro positivo."
        }
        require(currentGrades.size <= totalEvaluations) {
            "O número de notas lançadas não pode ser maior que o total de avaliações."
        }

        val sum = currentGrades.sum()
        val remainingEvaluations = totalEvaluations - currentGrades.size
        val currentAverage = if (currentGrades.isNotEmpty()) round1(sum / currentGrades.size) else 0.0

        if (remainingEvaluations > 0) {
            val neededTotal = UFC_DIRECT_APPROVAL * totalEvaluations
            val neededPerRemaining = (neededTotal - sum) / remainingEvaluations
            return NeededGradeResult(
                situation = if (neededPerRemaining <= 0.0) GradeSituation.APROVADO else GradeSituation.EM_CURSO,
                currentAverage = currentAverage,
                neededForDirect = max(0.0, round1(neededPerRemaining)),
                neededForFinal = null,
            )
        }

        if (currentAverage >= UFC_DIRECT_APPROVAL) {
            return NeededGradeResult(
                situation = GradeSituation.APROVADO,
                currentAverage = currentAverage,
                neededForDirect = 0.0,
                neededForFinal = null,
            )
        }

        if (currentAverage < UFC_FINAL_ELIGIBILITY_MIN) {
            return NeededGradeResult(
                situation = GradeSituation.REPROVADO,
                currentAverage = currentAverage,
                neededForDirect = null,
                neededForFinal = null,
            )
        }

        val requiredAf = max(
            UFC_FINAL_MIN_SCORE,
            UFC_FINAL_TARGET_AVERAGE * 2.0 - currentAverage,
        )

        return NeededGradeResult(
            situation = GradeSituation.FINAL,
            currentAverage = currentAverage,
            neededForDirect = null,
            neededForFinal = round1(requiredAf),
        )
    }
}

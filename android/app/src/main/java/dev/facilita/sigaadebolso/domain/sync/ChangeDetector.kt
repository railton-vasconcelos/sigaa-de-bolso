package dev.facilita.sigaadebolso.domain.sync

import dev.facilita.sigaadebolso.domain.model.CourseMaterialSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import kotlin.math.abs

sealed interface AcademicChange {
    val courseKey: String
    val courseCode: String
    val courseName: String

    data class NewGrade(
        override val courseKey: String,
        override val courseCode: String,
        override val courseName: String,
        val label: String,
        val score: Double,
        val updatedExisting: Boolean,
    ) : AcademicChange

    data class NewAbsence(
        override val courseKey: String,
        override val courseCode: String,
        override val courseName: String,
        val deltaHours: Double,
        val totalAbsencesHours: Double,
    ) : AcademicChange

    data class AbsenceLimitWarning(
        override val courseKey: String,
        override val courseCode: String,
        override val courseName: String,
        val thresholdPercent: Int,
        val usedPercent: Int,
        val remainingHours: Double,
        val remainingMeetings: Int,
    ) : AcademicChange

    data class NewMaterial(
        override val courseKey: String,
        override val courseCode: String,
        override val courseName: String,
        val materialTitle: String,
        val materialType: String,
    ) : AcademicChange
}

/**
 * Compara o snapshot anterior com o novo snapshot (100% local) para gerar alertas úteis sem spam:
 * - No primeiro sync de uma turma, evita disparar notas/faltas/arquivos antigos; apenas alerta
 *   caso a cadeira já esteja em >= 75% ou >= 80% do limite de 25% de faltas.
 * - No limite de faltas, emite alerta ao cruzar 75% e escala novamente ao cruzar 80%.
 */
object ChangeDetector {
    const val WARNING_THRESHOLD_RATIO = 0.75
    const val CRITICAL_THRESHOLD_RATIO = 0.80
    private const val EPSILON = 0.001

    fun detect(
        previous: List<CourseSnapshot>,
        next: List<CourseSnapshot>,
    ): List<AcademicChange> {
        val prevByKey = previous.associateBy { it.courseKey }
        val changes = mutableListOf<AcademicChange>()

        for (course in next) {
            val prev = prevByKey[course.courseKey]
            val prevRatio = prev?.computedAllowance()?.usedRatio ?: 0.0
            val nextAllowance = course.computedAllowance()

            if (nextAllowance != null) {
                val prevTier = thresholdTier(prevRatio)
                val nextTier = thresholdTier(nextAllowance.usedRatio)
                if (nextTier > prevTier) {
                    changes.add(
                        AcademicChange.AbsenceLimitWarning(
                            courseKey = course.courseKey,
                            courseCode = course.code,
                            courseName = course.name,
                            thresholdPercent = nextTier,
                            usedPercent = (nextAllowance.usedRatio * 100.0).toInt(),
                            remainingHours = nextAllowance.remainingHours,
                            remainingMeetings = nextAllowance.remainingMeetings,
                        ),
                    )
                }
            }

            if (prev == null) {
                continue
            }

            detectGrades(prev, course, changes)
            detectAbsences(prev, course, changes)
            detectMaterials(prev, course, changes)
        }

        return changes
    }

    private fun thresholdTier(usedRatio: Double): Int = when {
        usedRatio + EPSILON >= CRITICAL_THRESHOLD_RATIO -> 80
        usedRatio + EPSILON >= WARNING_THRESHOLD_RATIO -> 75
        else -> 0
    }

    private fun detectGrades(
        prev: CourseSnapshot,
        next: CourseSnapshot,
        out: MutableList<AcademicChange>,
    ) {
        val nextGrades = next.grades ?: return
        val prevItemsByLabel = prev.grades?.items
            ?.associateBy { it.label.trim().lowercase() }
            .orEmpty()

        for (item in nextGrades.items) {
            val score = item.score ?: continue
            val prevScore = prevItemsByLabel[item.label.trim().lowercase()]?.score
            if (prevScore == null) {
                out.add(
                    AcademicChange.NewGrade(
                        courseKey = next.courseKey,
                        courseCode = next.code,
                        courseName = next.name,
                        label = item.label,
                        score = score,
                        updatedExisting = false,
                    ),
                )
            } else if (abs(score - prevScore) > EPSILON) {
                out.add(
                    AcademicChange.NewGrade(
                        courseKey = next.courseKey,
                        courseCode = next.code,
                        courseName = next.name,
                        label = item.label,
                        score = score,
                        updatedExisting = true,
                    ),
                )
            }
        }
    }

    private fun detectAbsences(
        prev: CourseSnapshot,
        next: CourseSnapshot,
        out: MutableList<AcademicChange>,
    ) {
        val prevTotal = prev.attendance?.totalAbsencesHours ?: return
        val nextTotal = next.attendance?.totalAbsencesHours ?: return
        val delta = nextTotal - prevTotal
        if (delta > EPSILON) {
            out.add(
                AcademicChange.NewAbsence(
                    courseKey = next.courseKey,
                    courseCode = next.code,
                    courseName = next.name,
                    deltaHours = delta,
                    totalAbsencesHours = nextTotal,
                ),
            )
        }
    }

    private fun detectMaterials(
        prev: CourseSnapshot,
        next: CourseSnapshot,
        out: MutableList<AcademicChange>,
    ) {
        val nextInfo = next.info ?: return
        val prevKeys = prev.info?.allMaterials()
            ?.map { materialIdentityKey(it) }
            ?.toSet()
            .orEmpty()

        val seenNew = mutableSetOf<String>()
        for (material in nextInfo.allMaterials()) {
            val key = materialIdentityKey(material)
            if (key !in prevKeys && seenNew.add(key)) {
                out.add(
                    AcademicChange.NewMaterial(
                        courseKey = next.courseKey,
                        courseCode = next.code,
                        courseName = next.name,
                        materialTitle = material.title,
                        materialType = material.type,
                    ),
                )
            }
        }
    }

    private fun materialIdentityKey(material: CourseMaterialSnapshot): String =
        "${material.topicTitle.orEmpty().trim().lowercase()}|${material.title.trim().lowercase()}|${material.type}"
}

package dev.facilita.sigaadebolso.domain.sync

import dev.facilita.sigaadebolso.domain.model.AttendanceSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseInfoSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseMaterialSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseTopicSnapshot
import dev.facilita.sigaadebolso.domain.model.GradeItemSnapshot
import dev.facilita.sigaadebolso.domain.model.GradesSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangeDetectorTest {
    private fun baseCourse(
        absences: Double = 0.0,
        workload: Double = 64.0,
        hpm: Double = 2.0,
        grades: List<GradeItemSnapshot> = emptyList(),
        materials: List<CourseMaterialSnapshot> = emptyList(),
    ): CourseSnapshot = CourseSnapshot(
        courseKey = "turma:101",
        idTurma = "101",
        code = "CK0101",
        name = "Estruturas de Dados",
        section = "01",
        semester = "2026.2",
        scheduleRaw = "SEG 14:00-16:00",
        slots = emptyList(),
        location = "Bloco 910 - Sala 04",
        blockNumber = "910",
        info = CourseInfoSnapshot(
            topics = if (materials.isEmpty()) emptyList() else listOf(CourseTopicSnapshot(title = "T1", materials = materials)),
        ),
        attendance = AttendanceSnapshot(
            workloadHours = workload,
            hoursPerMeeting = hpm,
            totalAbsencesHours = absences,
        ),
        grades = GradesSnapshot(items = grades),
    )

    @Test
    fun `first sync suppresses grade absence and material noise but warns at 75 percent`() {
        val next = listOf(
            baseCourse(
                absences = 12.0, // 12 / 16 = 75%
                grades = listOf(GradeItemSnapshot(label = "AP1", score = 8.5)),
                materials = listOf(CourseMaterialSnapshot(title = "Slides_01.pdf", topicTitle = "T1", type = "FILE")),
            ),
        )

        val changes = ChangeDetector.detect(previous = emptyList(), next = next)
        assertEquals(1, changes.size)
        val warning = changes.single() as AcademicChange.AbsenceLimitWarning
        assertEquals(75, warning.thresholdPercent)
        assertEquals(4.0, warning.remainingHours, 0.001)
        assertEquals(2, warning.remainingMeetings)
    }

    @Test
    fun `detects new grade updated grade absence increase escalation to 80 percent and new material`() {
        val previous = listOf(
            baseCourse(
                absences = 12.0, // 75%
                grades = listOf(
                    GradeItemSnapshot(label = "AP1", score = 7.0),
                    GradeItemSnapshot(label = "AP2", score = null),
                ),
                materials = listOf(CourseMaterialSnapshot(title = "Slides_01.pdf", topicTitle = "T1", type = "FILE")),
            ),
        )

        val next = listOf(
            baseCourse(
                absences = 14.0, // 87.5% -> cruza 80%
                grades = listOf(
                    GradeItemSnapshot(label = "AP1", score = 7.5),
                    GradeItemSnapshot(label = "AP2", score = 8.0),
                ),
                materials = listOf(
                    CourseMaterialSnapshot(title = "Slides_01.pdf", topicTitle = "T1", type = "FILE"),
                    CourseMaterialSnapshot(title = "Tarefa 01", topicTitle = "T1", type = "ASSIGNMENT"),
                ),
            ),
        )

        val changes = ChangeDetector.detect(previous = previous, next = next)

        val warnings = changes.filterIsInstance<AcademicChange.AbsenceLimitWarning>()
        assertEquals(1, warnings.size)
        assertEquals(80, warnings.single().thresholdPercent)

        val gradeChanges = changes.filterIsInstance<AcademicChange.NewGrade>()
        assertEquals(2, gradeChanges.size)
        assertTrue(gradeChanges.any { it.label == "AP1" && it.updatedExisting && it.score == 7.5 })
        assertTrue(gradeChanges.any { it.label == "AP2" && !it.updatedExisting && it.score == 8.0 })

        val absenceChanges = changes.filterIsInstance<AcademicChange.NewAbsence>()
        assertEquals(1, absenceChanges.size)
        assertEquals(2.0, absenceChanges.single().deltaHours, 0.001)

        val materialChanges = changes.filterIsInstance<AcademicChange.NewMaterial>()
        assertEquals(1, materialChanges.size)
        assertEquals("Tarefa 01", materialChanges.single().materialTitle)
    }

    @Test
    fun `does not re-emit limit warning when ratio stays inside same tier`() {
        val previous = listOf(baseCourse(absences = 14.0)) // 87.5% (tier 80)
        val next = listOf(baseCourse(absences = 14.0)) // 87.5% (tier 80)

        val changes = ChangeDetector.detect(previous = previous, next = next)
        assertTrue(changes.isEmpty())
    }
}

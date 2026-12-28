package dev.facilita.sigaadebolso.widget

import dev.facilita.sigaadebolso.domain.model.AttendanceSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.GradeItemSnapshot
import dev.facilita.sigaadebolso.domain.model.GradesSnapshot
import dev.facilita.sigaadebolso.domain.model.SyncMeta
import dev.facilita.sigaadebolso.domain.model.TimeSlotSnapshot
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class WidgetStateMapperTest {

    private fun sampleCourse(
        key: String = "turma:101",
        code: String = "CB0535",
        name: String = "Cálculo Diferencial I",
        block: String? = "919",
        location: String? = "Bloco 919 · Sala 05",
        weekday: Int = 2,
        start: String = "14:00",
        end: String = "16:00",
        workload: Double? = 64.0,
        hoursPerMeeting: Double? = 2.0,
        absencesHours: Double = 4.0,
        grades: GradesSnapshot? = GradesSnapshot(
            items = listOf(
                GradeItemSnapshot(label = "AP1", score = 8.0),
                GradeItemSnapshot(label = "AP2", score = null),
            ),
        ),
    ): CourseSnapshot = CourseSnapshot(
        courseKey = key,
        idTurma = key.removePrefix("turma:"),
        code = code,
        name = name,
        section = "01",
        semester = "2026.2",
        scheduleRaw = "2T34",
        slots = listOf(
            TimeSlotSnapshot(
                weekdaySigaa = weekday,
                startTime = start,
                endTime = end,
                durationMinutes = 120,
            ),
        ),
        location = location,
        blockNumber = block,
        attendance = AttendanceSnapshot(
            workloadHours = workload,
            hoursPerMeeting = hoursPerMeeting,
            totalAbsencesHours = absencesHours,
            maxAbsencesHours = workload?.let { it * 0.25 },
        ),
        grades = grades,
        updatedAtMillis = 0L,
    )

    @Test
    fun `unconfigured widget with cached courses prompts selection`() {
        val state = WidgetStateMapper.mapCourseCard(
            course = null,
            hasAnyCoursesInCache = true,
            now = LocalDateTime.of(2026, 8, 17, 10, 0),
            isDarkTheme = true,
            wasConfigured = false,
        )

        assertNull(state.courseKey)
        assertEquals("Escolha a cadeira", state.name)
        assertFalse(state.isConfigured)
        assertFalse(state.isMissingCourse)
        assertTrue(state.isDarkTheme)
    }

    @Test
    fun `missing configured course after logout prompts reconnect`() {
        val state = WidgetStateMapper.mapCourseCard(
            course = null,
            hasAnyCoursesInCache = false,
            now = LocalDateTime.of(2026, 8, 17, 10, 0),
            isDarkTheme = false,
            wasConfigured = true,
        )

        assertNull(state.courseKey)
        assertEquals("Sem turmas em cache", state.name)
        assertEquals("Sessão desconectada", state.nextScheduleLine)
        assertTrue(state.isMissingCourse)
        assertFalse(state.isDarkTheme)
    }

    @Test
    fun `configured course maps schedule in progress, bloco url, absences and grades`() {
        val course = sampleCourse(absencesHours = 4.0)
        val now = LocalDateTime.of(2026, 8, 17, 14, 30) // Monday in progress

        val state = WidgetStateMapper.mapCourseCard(
            course = course,
            hasAnyCoursesInCache = true,
            now = now,
        )

        assertEquals("turma:101", state.courseKey)
        assertEquals("CB0535", state.code)
        assertEquals("919", state.blockNumber)
        assertEquals("https://facilita.dev/bloco/?q=919", state.blocoUrl)
        assertEquals("AGORA · 90 min", state.nextScheduleLine)
        assertEquals("4h/16h", state.absencesShortLine)
        assertEquals("Folga 12h (6 dias)", state.absencesDetailLine)
        assertEquals(TrafficLightStatus.OK, state.status)
        assertEquals("Média 8,0", state.gradeShortLine)
        assertEquals("Média 8,0 · Precisa 6,0", state.gradeSummaryLine)
    }

    @Test
    fun `configured course respects excluded dates when resolving next schedule`() {
        val course = sampleCourse(weekday = 2, start = "14:00", end = "16:00")
        val monday = LocalDate.of(2026, 9, 7) // holiday
        val now = monday.atTime(9, 0)

        val state = WidgetStateMapper.mapCourseCard(
            course = course,
            hasAnyCoursesInCache = true,
            now = now,
            excludedDates = setOf(monday),
        )

        assertEquals("SEG · 14:00–16:00", state.nextScheduleLine)
    }

    @Test
    fun `configured course shows today label when upcoming on same day`() {
        val course = sampleCourse(weekday = 2, start = "14:00", end = "16:00")
        val now = LocalDateTime.of(2026, 8, 17, 10, 0)

        val state = WidgetStateMapper.mapCourseCard(
            course = course,
            hasAnyCoursesInCache = true,
            now = now,
        )

        assertEquals("HOJE · 14:00–16:00", state.nextScheduleLine)
    }

    @Test
    fun `course without workload handles absences gracefully and without block hides url`() {
        val course = sampleCourse(
            block = null,
            location = null,
            workload = null,
            hoursPerMeeting = null,
            absencesHours = 2.0,
            grades = GradesSnapshot(items = emptyList()),
        )

        val state = WidgetStateMapper.mapCourseCard(
            course = course,
            hasAnyCoursesInCache = true,
            now = LocalDateTime.of(2026, 8, 17, 10, 0),
        )

        assertNull(state.blockNumber)
        assertNull(state.blocoUrl)
        assertEquals("Local não informado", state.locationLine)
        assertEquals("2h reg.", state.absencesShortLine)
        assertEquals("Sem carga horária", state.absencesDetailLine)
        assertEquals("Sem notas", state.gradeShortLine)
    }

    @Test
    fun `grade summary handles final exam, approval and failure states`() {
        val afCourse = sampleCourse(
            grades = GradesSnapshot(
                items = listOf(
                    GradeItemSnapshot("AP1", score = 5.0),
                    GradeItemSnapshot("AP2", score = 6.0),
                ),
            ),
        )
        assertEquals("Média 5,5 · AF 4,5", WidgetStateMapper.formatGradeSummary(afCourse).second)

        val approvedCourse = sampleCourse(
            grades = GradesSnapshot(
                items = listOf(
                    GradeItemSnapshot("AP1", score = 8.0),
                    GradeItemSnapshot("AP2", score = 7.0),
                ),
            ),
        )
        assertEquals("Média 7,5 · Aprovado", WidgetStateMapper.formatGradeSummary(approvedCourse).second)

        val failedCourse = sampleCourse(
            grades = GradesSnapshot(
                items = listOf(
                    GradeItemSnapshot("AP1", score = 3.0),
                    GradeItemSnapshot("AP2", score = 3.6),
                ),
            ),
        )
        assertEquals("Média 3,3 · Abaixo 4,0", WidgetStateMapper.formatGradeSummary(failedCourse).second)
    }

    @Test
    fun `overview sorts by danger then warn then ok and counts totals`() {
        val okCourse = sampleCourse(key = "turma:1", code = "AAA100", absencesHours = 2.0)
        val warnCourse = sampleCourse(key = "turma:2", code = "BBB200", absencesHours = 10.0)
        val dangerCourse = sampleCourse(
            key = "turma:3",
            code = "CCC300",
            absencesHours = 14.0,
            block = "924",
            grades = GradesSnapshot(items = emptyList(), reportedAverage = 6.5),
        )
        val noChCourse = sampleCourse(
            key = "turma:4",
            code = "DDD400",
            workload = null,
            hoursPerMeeting = null,
            absencesHours = 0.0,
            grades = null,
        )

        val syncInstant = Instant.parse("2026-12-28T02:30:00Z").toEpochMilli() // 27/12 23:30 BRT
        val state = WidgetStateMapper.mapOverview(
            courses = listOf(okCourse, noChCourse, warnCourse, dangerCourse),
            syncMeta = SyncMeta(
                semester = "2026.2",
                lastSyncedAtMillis = syncInstant,
                lastAttemptAtMillis = syncInstant,
                lastError = null,
            ),
            isDarkTheme = false,
        )

        assertEquals("2026.2", state.semesterLabel)
        assertEquals("Sync 27/12 23:30", state.lastSyncLabel)
        assertFalse(state.isDarkTheme)
        assertEquals(2, state.okCount)
        assertEquals(1, state.warnCount)
        assertEquals(1, state.dangerCount)

        assertEquals(listOf("CCC300", "BBB200", "AAA100", "DDD400"), state.items.map { it.code })
        assertEquals("https://facilita.dev/bloco/?q=924", state.items.first().blocoUrl)
        assertEquals("14h/16h · 1d", state.items.first().absencesText)
        assertEquals("6,5", state.items.first().gradeText)
        assertEquals("0h reg.", state.items.last().absencesText)
        assertEquals("—", state.items.last().gradeText)
    }

    @Test
    fun `absences summary uses singular dia when remainingMeetings is one`() {
        val course = sampleCourse(workload = 64.0, hoursPerMeeting = 2.0, absencesHours = 14.0)
        assertEquals("14h/16h" to "Folga 2h (1 dia)", WidgetStateMapper.formatAbsencesSummary(course))

        val maxed = sampleCourse(workload = 64.0, hoursPerMeeting = 2.0, absencesHours = 16.0)
        assertEquals("16h/16h" to "Limite atingido", WidgetStateMapper.formatAbsencesSummary(maxed))
    }

    @Test
    fun `formatters handle fractional hours and short traffic labels`() {
        assertEquals("1,5h", WidgetStateMapper.formatHoursPtBr(1.5))
        assertEquals("4h", WidgetStateMapper.formatHoursPtBr(4.0))
        assertEquals("OK", WidgetStateMapper.trafficLightShortLabel(TrafficLightStatus.OK))
        assertEquals("ATN", WidgetStateMapper.trafficLightShortLabel(TrafficLightStatus.WARN))
        assertEquals("CRT", WidgetStateMapper.trafficLightShortLabel(TrafficLightStatus.DANGER))
    }
}

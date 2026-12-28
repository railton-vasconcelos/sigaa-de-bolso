package dev.facilita.sigaadebolso.widget

import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.SyncMeta
import dev.facilita.sigaadebolso.domain.rules.GradeSituation
import dev.facilita.sigaadebolso.domain.rules.NextClassResolution
import dev.facilita.sigaadebolso.domain.rules.NextClassResolver
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WidgetCourseCardState(
    val courseKey: String?,
    val code: String,
    val name: String,
    val locationLine: String,
    val blockNumber: String?,
    val blocoUrl: String?,
    val nextScheduleLine: String,
    val absencesShortLine: String,
    val absencesDetailLine: String,
    val usedRatio: Float,
    val status: TrafficLightStatus,
    val gradeShortLine: String,
    val gradeSummaryLine: String,
    val isDarkTheme: Boolean,
    val isConfigured: Boolean,
    val isMissingCourse: Boolean,
)

data class WidgetOverviewItemState(
    val courseKey: String,
    val code: String,
    val name: String,
    val blockNumber: String?,
    val blocoUrl: String?,
    val status: TrafficLightStatus,
    val absencesText: String,
    val gradeText: String,
)

data class WidgetOverviewState(
    val semesterLabel: String,
    val lastSyncLabel: String,
    val okCount: Int,
    val warnCount: Int,
    val dangerCount: Int,
    val items: List<WidgetOverviewItemState>,
    val isDarkTheme: Boolean,
)

/**
 * Mapeamento puro (100% testável na JVM, sem Context/Glance) dos snapshots do Room
 * para os estados visuais dos widgets CourseCardWidget e SemesterOverviewWidget.
 */
object WidgetStateMapper {
    private val PT_BR: Locale = Locale.forLanguageTag("pt-BR")
    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", PT_BR)
    private val SYNC_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", PT_BR)
    private val FORTALEZA_ZONE: ZoneId = ZoneId.of("America/Fortaleza")

    fun mapCourseCard(
        course: CourseSnapshot?,
        hasAnyCoursesInCache: Boolean,
        now: LocalDateTime,
        excludedDates: Set<LocalDate> = emptySet(),
        semesterStart: LocalDate? = null,
        semesterEnd: LocalDate? = null,
        isDarkTheme: Boolean = true,
        wasConfigured: Boolean = false,
    ): WidgetCourseCardState {
        if (course == null) {
            val missing = wasConfigured && !hasAnyCoursesInCache
            return WidgetCourseCardState(
                courseKey = null,
                code = "SIGAA de Bolso",
                name = if (hasAnyCoursesInCache) {
                    "Escolha a cadeira"
                } else {
                    "Sem turmas em cache"
                },
                locationLine = if (hasAnyCoursesInCache) {
                    "Toque para vincular uma disciplina"
                } else {
                    "Toque para conectar no app"
                },
                blockNumber = null,
                blocoUrl = null,
                nextScheduleLine = if (missing) "Sessão desconectada" else "Configurar widget",
                absencesShortLine = "—",
                absencesDetailLine = "—",
                usedRatio = 0f,
                status = TrafficLightStatus.OK,
                gradeShortLine = "—",
                gradeSummaryLine = "—",
                isDarkTheme = isDarkTheme,
                isConfigured = wasConfigured,
                isMissingCourse = wasConfigured,
            )
        }

        val allowance = course.computedAllowance()
        val status = allowance?.status ?: TrafficLightStatus.OK
        val usedRatio = allowance?.usedRatio?.toFloat()?.coerceIn(0f, 1f) ?: 0f
        val (absencesShort, absencesDetail) = formatAbsencesSummary(course)
        val (gradeShort, gradeSummary) = formatGradeSummary(course)
        val nextScheduleLine = formatNextScheduleLine(
            course = course,
            now = now,
            excludedDates = excludedDates,
            semesterStart = semesterStart,
            semesterEnd = semesterEnd,
        )
        val blockNumber = course.blockNumber?.takeIf { it.isNotBlank() }

        return WidgetCourseCardState(
            courseKey = course.courseKey,
            code = course.code,
            name = course.name,
            locationLine = course.location?.takeIf { it.isNotBlank() }
                ?: blockNumber?.let { "Bloco $it" }
                ?: "Local não informado",
            blockNumber = blockNumber,
            blocoUrl = blockNumber?.let { NextClassResolver.buildBlocoUrl(it) },
            nextScheduleLine = nextScheduleLine,
            absencesShortLine = absencesShort,
            absencesDetailLine = absencesDetail,
            usedRatio = usedRatio,
            status = status,
            gradeShortLine = gradeShort,
            gradeSummaryLine = gradeSummary,
            isDarkTheme = isDarkTheme,
            isConfigured = true,
            isMissingCourse = false,
        )
    }

    fun mapOverview(
        courses: List<CourseSnapshot>,
        syncMeta: SyncMeta?,
        activeSemesterId: String? = null,
        isDarkTheme: Boolean = true,
    ): WidgetOverviewState {
        var ok = 0
        var warn = 0
        var danger = 0
        for (course in courses) {
            when (course.computedAllowance()?.status) {
                TrafficLightStatus.DANGER -> danger += 1
                TrafficLightStatus.WARN -> warn += 1
                TrafficLightStatus.OK, null -> ok += 1
            }
        }

        val sorted = courses.sortedWith(
            compareByDescending<CourseSnapshot> { course ->
                when (course.computedAllowance()?.status) {
                    TrafficLightStatus.DANGER -> 3
                    TrafficLightStatus.WARN -> 2
                    TrafficLightStatus.OK -> 1
                    null -> 0
                }
            }.thenBy { it.code }.thenBy { it.name },
        )

        val items = sorted.map { course ->
            val allowance = course.computedAllowance()
            val status = allowance?.status ?: TrafficLightStatus.OK
            val block = course.blockNumber?.takeIf { it.isNotBlank() }
            val absencesCompact = formatAbsencesCompact(course)
            val gradeCompact = extractPrimaryGradeText(course)

            WidgetOverviewItemState(
                courseKey = course.courseKey,
                code = course.code,
                name = course.name,
                blockNumber = block,
                blocoUrl = block?.let { NextClassResolver.buildBlocoUrl(it) },
                status = status,
                absencesText = absencesCompact,
                gradeText = gradeCompact,
            )
        }

        val semesterLabel = syncMeta?.semester?.takeIf { it.isNotBlank() }
            ?: activeSemesterId?.takeIf { it.isNotBlank() }
            ?: "Semestre"

        val lastSyncLabel = formatSyncLabel(syncMeta?.lastSyncedAtMillis)

        return WidgetOverviewState(
            semesterLabel = semesterLabel,
            lastSyncLabel = lastSyncLabel,
            okCount = ok,
            warnCount = warn,
            dangerCount = danger,
            items = items,
            isDarkTheme = isDarkTheme,
        )
    }

    fun formatNextScheduleLine(
        course: CourseSnapshot,
        now: LocalDateTime,
        excludedDates: Set<LocalDate> = emptySet(),
        semesterStart: LocalDate? = null,
        semesterEnd: LocalDate? = null,
    ): String {
        val scheduledSlots = course.toScheduledClassSlots(startDate = semesterStart, endDate = semesterEnd)
        val resolution = NextClassResolver.resolve(
            slots = scheduledSlots,
            now = now,
            excludedDates = excludedDates,
        )
        return when (resolution) {
            is NextClassResolution.InProgress ->
                "AGORA · ${resolution.minutesRemaining} min"
            is NextClassResolution.Upcoming -> {
                val day = if (resolution.isToday) {
                    "HOJE"
                } else {
                    shortDayOfWeekPtBr(resolution.startsAt.dayOfWeek)
                }
                "$day · ${resolution.slot.startTime.format(TIME_FMT)}–${resolution.slot.endTime.format(TIME_FMT)}"
            }
            NextClassResolution.None -> {
                val firstSlot = course.slots.minWithOrNull(compareBy({ it.weekdaySigaa }, { it.startTime }))
                if (firstSlot != null) {
                    "${weekdayShortPtBr(firstSlot.weekdaySigaa)} · ${firstSlot.startTime}–${firstSlot.endTime}"
                } else {
                    course.scheduleRaw?.takeIf { it.isNotBlank() } ?: "Horário pendente"
                }
            }
        }
    }

    fun formatAbsencesSummary(course: CourseSnapshot): Pair<String, String> {
        val allowance = course.computedAllowance()
        val usedHours = course.attendance?.totalAbsencesHours ?: 0.0
        if (allowance == null) {
            val short = "${formatHoursPtBr(usedHours)} reg."
            val detail = if (usedHours > 0.0) {
                "Sem carga horária"
            } else {
                "0h registradas"
            }
            return short to detail
        }

        val short = "${formatHoursPtBr(usedHours)}/${formatHoursPtBr(allowance.maxAbsencesHours)}"
        val meetingUnit = if (allowance.remainingMeetings == 1) "dia" else "dias"
        val detail = if (allowance.remainingHours <= 0.0) {
            "Limite atingido"
        } else {
            "Folga ${formatHoursPtBr(allowance.remainingHours)} (${allowance.remainingMeetings} $meetingUnit)"
        }
        return short to detail
    }

    fun formatAbsencesCompact(course: CourseSnapshot): String {
        val allowance = course.computedAllowance()
        val usedHours = course.attendance?.totalAbsencesHours ?: 0.0
        if (allowance == null) {
            return "${formatHoursPtBr(usedHours)} reg."
        }
        return "${formatHoursPtBr(usedHours)}/${formatHoursPtBr(allowance.maxAbsencesHours)} · ${allowance.remainingMeetings}d"
    }

    fun formatGradeSummary(course: CourseSnapshot): Pair<String, String> {
        val grades = course.grades ?: return "Sem notas" to "Sem notas ainda"
        val needed = course.computedNeededGrade()
        val hasScore = grades.items.any { it.score != null } ||
            grades.reportedAverage != null ||
            grades.finalAverage != null
        if (!hasScore) {
            return "Sem notas" to "Sem notas ainda"
        }

        val avg = grades.finalAverage ?: grades.reportedAverage ?: needed?.currentAverage
        val short = if (avg != null) "Média ${formatScorePtBr(avg)}" else "Lançada"
        val detail = when (needed?.situation) {
            GradeSituation.APROVADO -> "$short · Aprovado"
            GradeSituation.EM_CURSO -> needed.neededForDirect?.let {
                "$short · Precisa ${formatScorePtBr(it)}"
            } ?: short
            GradeSituation.FINAL -> needed.neededForFinal?.let {
                "$short · AF ${formatScorePtBr(it)}"
            } ?: "$short · AF"
            GradeSituation.REPROVADO -> "$short · Abaixo 4,0"
            null -> grades.situation?.takeIf { it.isNotBlank() }?.let { "$short · $it" } ?: short
        }
        return short to detail
    }

    fun extractPrimaryGradeText(course: CourseSnapshot): String {
        val grades = course.grades ?: return "—"
        val needed = course.computedNeededGrade()
        val hasScore = grades.items.any { it.score != null } ||
            grades.reportedAverage != null ||
            grades.finalAverage != null
        if (!hasScore) return "—"
        val avg = grades.finalAverage ?: grades.reportedAverage ?: needed?.currentAverage
        return avg?.let { formatScorePtBr(it) } ?: "—"
    }

    fun trafficLightShortLabel(status: TrafficLightStatus): String = when (status) {
        TrafficLightStatus.OK -> "OK"
        TrafficLightStatus.WARN -> "ATN"
        TrafficLightStatus.DANGER -> "CRT"
    }

    fun formatHoursPtBr(value: Double): String =
        if (value % 1.0 == 0.0) {
            "${value.toInt()}h"
        } else {
            String.format(PT_BR, "%.1fh", value)
        }

    fun formatScorePtBr(value: Double): String = String.format(PT_BR, "%.1f", value)

    fun formatSyncLabel(millis: Long?): String {
        if (millis == null || millis <= 0L) return "Sem sync"
        return "Sync ${SYNC_FMT.format(Instant.ofEpochMilli(millis).atZone(FORTALEZA_ZONE))}"
    }

    fun weekdayShortPtBr(weekdaySigaa: Int): String = when (weekdaySigaa) {
        2 -> "SEG"
        3 -> "TER"
        4 -> "QUA"
        5 -> "QUI"
        6 -> "SEX"
        7 -> "SÁB"
        else -> "?"
    }

    fun shortDayOfWeekPtBr(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "SEG"
        DayOfWeek.TUESDAY -> "TER"
        DayOfWeek.WEDNESDAY -> "QUA"
        DayOfWeek.THURSDAY -> "QUI"
        DayOfWeek.FRIDAY -> "SEX"
        DayOfWeek.SATURDAY -> "SÁB"
        DayOfWeek.SUNDAY -> "DOM"
    }
}

package dev.facilita.sigaadebolso.domain.calendar

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Serializable
data class CalendarHoliday(
    val date: String,
    val name: String,
    val scope: String,
)

@Serializable
data class CalendarRecess(
    val startDate: String,
    val endDate: String,
    val name: String,
    val scope: String,
)

@Serializable
data class CalendarSemester(
    val id: String,
    val verified: Boolean = false,
    val startDate: String,
    val endDate: String,
    val holidays: List<CalendarHoliday> = emptyList(),
    val recesses: List<CalendarRecess> = emptyList(),
)

@Serializable
data class UfcCalendarData(
    val sourceUrl: String = "https://www.ufc.br/calendario-universitario",
    val timezone: String = UfcCalendar.DEFAULT_TIMEZONE,
    val semesters: List<CalendarSemester> = emptyList(),
)

data class ExcludedCalendarDay(
    val date: LocalDate,
    val label: String,
    val scope: String,
)

object UfcCalendar {
    const val DEFAULT_TIMEZONE = "America/Fortaleza"
    val DEFAULT_CAMPUS_SCOPES = setOf("nacional", "ceara", "ufc", "fortaleza")

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun parse(rawJson: String): UfcCalendarData = json.decodeFromString(UfcCalendarData.serializer(), rawJson)

    fun findSemester(data: UfcCalendarData, semesterId: String?): CalendarSemester? {
        if (data.semesters.isEmpty()) return null
        if (!semesterId.isNullOrBlank()) {
            data.semesters.firstOrNull { it.id == semesterId.trim() }?.let { return it }
        }
        val today = LocalDate.now()
        data.semesters.firstOrNull { sem ->
            val start = runCatching { LocalDate.parse(sem.startDate) }.getOrNull() ?: return@firstOrNull false
            val end = runCatching { LocalDate.parse(sem.endDate) }.getOrNull() ?: return@firstOrNull false
            !today.isBefore(start) && !today.isAfter(end)
        }?.let { return it }
        return data.semesters.firstOrNull { sem ->
            val end = runCatching { LocalDate.parse(sem.endDate) }.getOrNull() ?: return@firstOrNull false
            !end.isBefore(today)
        } ?: data.semesters.last()
    }

    fun excludedDaysFor(
        semester: CalendarSemester,
        allowedScopes: Set<String> = DEFAULT_CAMPUS_SCOPES,
    ): List<ExcludedCalendarDay> {
        val byDate = linkedMapOf<LocalDate, ExcludedCalendarDay>()

        for (holiday in semester.holidays) {
            if (holiday.scope !in allowedScopes) continue
            val date = runCatching { LocalDate.parse(holiday.date) }.getOrNull() ?: continue
            byDate[date] = ExcludedCalendarDay(
                date = date,
                label = holiday.name,
                scope = holiday.scope,
            )
        }

        for (recess in semester.recesses) {
            if (recess.scope !in allowedScopes) continue
            val start = runCatching { LocalDate.parse(recess.startDate) }.getOrNull() ?: continue
            val end = runCatching { LocalDate.parse(recess.endDate) }.getOrNull() ?: continue
            if (end.isBefore(start)) continue
            var cursor = start
            while (!cursor.isAfter(end)) {
                byDate.putIfAbsent(
                    cursor,
                    ExcludedCalendarDay(
                        date = cursor,
                        label = recess.name,
                        scope = recess.scope,
                    ),
                )
                cursor = cursor.plusDays(1)
            }
        }

        return byDate.values.sortedBy { it.date }
    }

    fun excludedDatesSet(
        semester: CalendarSemester,
        allowedScopes: Set<String> = DEFAULT_CAMPUS_SCOPES,
    ): Set<LocalDate> = excludedDaysFor(semester, allowedScopes).map { it.date }.toSet()
}

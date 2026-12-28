package dev.facilita.sigaadebolso.domain.calendar

import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.rules.NextClassResolver
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Gerador RFC 5545 (.ics) em paridade com web/src/features/agenda/lib/ics.ts + calendar-builder.ts.
 * Converte UNTIL para UTC-3 (dia seguinte às 02:59:59Z) para não cortar aulas noturnas (21:00–22:00)
 * e avança DTSTART +7 dias quando a primeira ocorrência cai em feriado/recesso.
 */
object IcsExporter {
    private const val CRLF = "\r\n"
    private const val DEFAULT_BLOCO_BASE_URL = "https://facilita.dev/bloco"

    private val COMPACT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val COMPACT_UTC_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    fun formatUntilUtc(untilDate: LocalDate): String {
        val nextDay = untilDate.plusDays(1)
        return "${nextDay.format(COMPACT_DATE)}T025959Z"
    }

    fun buildIcs(
        courses: List<CourseSnapshot>,
        semesterId: String,
        semesterStartDate: LocalDate,
        semesterEndDate: LocalDate,
        excludedDates: Set<LocalDate> = emptySet(),
        timezone: String = UfcCalendar.DEFAULT_TIMEZONE,
        reminderMinutes: Int = 15,
        nowUtc: Instant = Instant.now(),
    ): String {
        val dtStamp = nowUtc.atOffset(ZoneOffset.UTC).format(COMPACT_UTC_STAMP)
        val lines = mutableListOf<String>()

        lines.add("BEGIN:VCALENDAR")
        lines.add("VERSION:2.0")
        lines.add("PRODID:-//Facilita//SIGAA de Bolso//PT-BR")
        lines.add("CALSCALE:GREGORIAN")
        lines.add("METHOD:PUBLISH")
        lines.add("X-WR-CALNAME:${escapeIcsText("UFC — $semesterId")}")
        lines.add("X-WR-TIMEZONE:$timezone")
        lines.addAll(buildTimezoneBlock(timezone))

        val safeExcluded = excludedDates.toSortedSet()

        for (course in courses) {
            val slots = course.toScheduledClassSlots(
                startDate = semesterStartDate,
                endDate = semesterEndDate,
            )
            for (slot in slots) {
                val targetDay = NextClassResolver.sigaaWeekdayToDayOfWeek(slot.weekdaySigaa)
                var firstDate = firstOccurrenceOnOrAfter(semesterStartDate, targetDay)
                while (firstDate in safeExcluded && !firstDate.isAfter(semesterEndDate)) {
                    firstDate = firstDate.plusDays(7)
                }
                if (firstDate.isAfter(semesterEndDate)) continue

                val matchingExdates = safeExcluded.filter { ex ->
                    ex.dayOfWeek == targetDay &&
                        ex.isAfter(firstDate) &&
                        !ex.isAfter(semesterEndDate)
                }

                val summary = "${course.code} — ${course.name}"
                val startToken = formatLocalDateTime(firstDate, slot.startTime)
                val endToken = formatLocalDateTime(firstDate, slot.endTime)
                val uid = buildUid(semesterId, course.courseKey, slot.weekdaySigaa, slot.startTime)
                val description = buildString {
                    append(course.code)
                    append(" — ")
                    append(course.name)
                    if (!course.section.isNullOrBlank()) {
                        append(" (Turma ")
                        append(course.section)
                        append(")")
                    }
                    if (!course.blockNumber.isNullOrBlank()) {
                        append("\nMapa do bloco: ")
                        append(NextClassResolver.buildBlocoUrl(course.blockNumber, DEFAULT_BLOCO_BASE_URL))
                    }
                }

                lines.add("BEGIN:VEVENT")
                lines.add("UID:$uid")
                lines.add("DTSTAMP:$dtStamp")
                lines.add("SUMMARY:${escapeIcsText(summary)}")
                lines.add("DTSTART;TZID=$timezone:$startToken")
                lines.add("DTEND;TZID=$timezone:$endToken")
                lines.add("RRULE:FREQ=WEEKLY;UNTIL=${formatUntilUtc(semesterEndDate)}")

                if (matchingExdates.isNotEmpty()) {
                    val exdatesValue = matchingExdates.joinToString(",") { formatLocalDateTime(it, slot.startTime) }
                    lines.add("EXDATE;TZID=$timezone:$exdatesValue")
                }

                if (!course.location.isNullOrBlank()) {
                    lines.add("LOCATION:${escapeIcsText(course.location)}")
                }
                lines.add("DESCRIPTION:${escapeIcsText(description)}")

                if (reminderMinutes > 0) {
                    lines.add("BEGIN:VALARM")
                    lines.add("TRIGGER:-PT${reminderMinutes}M")
                    lines.add("ACTION:DISPLAY")
                    lines.add("DESCRIPTION:${escapeIcsText("Aula em $reminderMinutes min: $summary")}")
                    lines.add("END:VALARM")
                }

                lines.add("END:VEVENT")
            }
        }

        lines.add("END:VCALENDAR")
        return lines.joinToString(CRLF) + CRLF
    }

    private fun firstOccurrenceOnOrAfter(startDate: LocalDate, targetDay: java.time.DayOfWeek): LocalDate {
        val diff = (targetDay.value - startDate.dayOfWeek.value + 7) % 7
        return startDate.plusDays(diff.toLong())
    }

    private fun formatLocalDateTime(date: LocalDate, time: LocalTime): String =
        String.format(
            Locale.US,
            "%sT%02d%02d00",
            date.format(COMPACT_DATE),
            time.hour,
            time.minute,
        )

    private fun buildUid(
        semesterId: String,
        courseKey: String,
        weekdaySigaa: Int,
        startTime: LocalTime,
    ): String {
        val sanitizedKey = courseKey.replace(Regex("[^A-Za-z0-9._-]"), "-")
        val sanitizedSem = semesterId.replace(Regex("[^A-Za-z0-9._-]"), "-")
        return "$sanitizedSem-$sanitizedKey-d$weekdaySigaa-${startTime.hour}h${startTime.minute}@sigaa-de-bolso.facilita.dev"
    }

    private fun buildTimezoneBlock(tzid: String): List<String> = listOf(
        "BEGIN:VTIMEZONE",
        "TZID:$tzid",
        "BEGIN:STANDARD",
        "DTSTART:19700101T000000",
        "TZOFFSETFROM:-0300",
        "TZOFFSETTO:-0300",
        "TZNAME:-03",
        "END:STANDARD",
        "END:VTIMEZONE",
    )

    private fun escapeIcsText(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\n")
        .replace(";", "\\;")
        .replace(",", "\\,")
}

package dev.facilita.sigaadebolso.domain.rules

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class ScheduledClassSlot(
    val courseCode: String,
    val courseName: String,
    val weekdaySigaa: Int,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val location: String?,
    val blockNumber: String?,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
)

sealed interface NextClassResolution {
    data class InProgress(
        val slot: ScheduledClassSlot,
        val endsAt: LocalDateTime,
        val minutesRemaining: Long,
    ) : NextClassResolution

    data class Upcoming(
        val slot: ScheduledClassSlot,
        val startsAt: LocalDateTime,
        val endsAt: LocalDateTime,
        val isToday: Boolean,
    ) : NextClassResolution

    data object None : NextClassResolution
}

/**
 * Resolve a aula em andamento ou próxima ocorrência válida no semestre,
 * ignorando feriados/recessos e respeitando a janela startDate..endDate de cada turma.
 */
object NextClassResolver {
    private const val DEFAULT_BLOCO_URL = "https://facilita.dev/bloco"

    fun sigaaWeekdayToDayOfWeek(weekday: Int): DayOfWeek = when (weekday) {
        2 -> DayOfWeek.MONDAY
        3 -> DayOfWeek.TUESDAY
        4 -> DayOfWeek.WEDNESDAY
        5 -> DayOfWeek.THURSDAY
        6 -> DayOfWeek.FRIDAY
        7 -> DayOfWeek.SATURDAY
        else -> throw IllegalArgumentException("Dia da semana SIGAA inválido: $weekday (esperado 2..7).")
    }

    fun buildBlocoUrl(blockNumber: String, baseUrl: String = DEFAULT_BLOCO_URL): String {
        val cleanBase = baseUrl.trimEnd('/')
        val encoded = URLEncoder.encode(blockNumber, StandardCharsets.UTF_8.name())
        return "$cleanBase/?q=$encoded"
    }

    private fun ScheduledClassSlot.isActiveOn(date: LocalDate, excludedDates: Set<LocalDate>): Boolean {
        if (date in excludedDates) return false
        if (startDate != null && date.isBefore(startDate)) return false
        if (endDate != null && date.isAfter(endDate)) return false
        return sigaaWeekdayToDayOfWeek(weekdaySigaa) == date.dayOfWeek
    }

    fun resolve(
        slots: List<ScheduledClassSlot>,
        now: LocalDateTime,
        excludedDates: Set<LocalDate> = emptySet(),
        lookaheadDays: Int = 14,
    ): NextClassResolution {
        if (slots.isEmpty()) return NextClassResolution.None

        val today = now.toLocalDate()
        val currentTime = now.toLocalTime()

        val inProgressSlot = slots
            .filter { slot ->
                slot.isActiveOn(today, excludedDates) &&
                    !currentTime.isBefore(slot.startTime) &&
                    currentTime.isBefore(slot.endTime)
            }
            .minByOrNull { it.endTime }

        if (inProgressSlot != null) {
            val endsAt = LocalDateTime.of(today, inProgressSlot.endTime)
            val minutesRemaining = Duration.between(now, endsAt).toMinutes().coerceAtLeast(0L)
            return NextClassResolution.InProgress(
                slot = inProgressSlot,
                endsAt = endsAt,
                minutesRemaining = minutesRemaining,
            )
        }

        val safeLookahead = lookaheadDays.coerceAtLeast(0)
        for (offset in 0..safeLookahead) {
            val candidateDate = today.plusDays(offset.toLong())
            val nextSlot = slots
                .filter { slot ->
                    slot.isActiveOn(candidateDate, excludedDates) &&
                        (offset > 0 || slot.startTime.isAfter(currentTime))
                }
                .minByOrNull { it.startTime }

            if (nextSlot != null) {
                return NextClassResolution.Upcoming(
                    slot = nextSlot,
                    startsAt = LocalDateTime.of(candidateDate, nextSlot.startTime),
                    endsAt = LocalDateTime.of(candidateDate, nextSlot.endTime),
                    isToday = offset == 0,
                )
            }
        }

        return NextClassResolution.None
    }
}

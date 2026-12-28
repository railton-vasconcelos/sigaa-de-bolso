package dev.facilita.sigaadebolso.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NextClassResolverTest {
    private val calcMonday = ScheduledClassSlot(
        courseCode = "CB0535",
        courseName = "Cálculo II",
        weekdaySigaa = 2,
        startTime = LocalTime.of(14, 0),
        endTime = LocalTime.of(16, 0),
        location = "Bloco 919 - Sala 05",
        blockNumber = "919",
        startDate = LocalDate.of(2026, 8, 10),
        endDate = LocalDate.of(2026, 12, 11),
    )

    private val physWednesday = ScheduledClassSlot(
        courseCode = "CD0505",
        courseName = "Física I",
        weekdaySigaa = 4,
        startTime = LocalTime.of(16, 0),
        endTime = LocalTime.of(18, 0),
        location = "Sala 1067 - Bloco 924",
        blockNumber = "924",
        startDate = LocalDate.of(2026, 8, 10),
        endDate = LocalDate.of(2026, 12, 11),
    )

    @Test
    fun `retorna InProgress quando ha aula em andamento`() {
        val now = LocalDateTime.of(2026, 8, 10, 14, 30) // Segunda 14:30
        val result = NextClassResolver.resolve(listOf(calcMonday, physWednesday), now)

        assertTrue(result is NextClassResolution.InProgress)
        val inProgress = result as NextClassResolution.InProgress
        assertEquals("CB0535", inProgress.slot.courseCode)
        assertEquals(90L, inProgress.minutesRemaining)
    }

    @Test
    fun `retorna Upcoming no mesmo dia quando proxima aula ainda vai comecar`() {
        val now = LocalDateTime.of(2026, 8, 10, 10, 0) // Segunda 10:00
        val result = NextClassResolver.resolve(listOf(calcMonday, physWednesday), now)

        assertTrue(result is NextClassResolution.Upcoming)
        val upcoming = result as NextClassResolution.Upcoming
        assertEquals("CB0535", upcoming.slot.courseCode)
        assertTrue(upcoming.isToday)
        assertEquals(LocalDateTime.of(2026, 8, 10, 14, 0), upcoming.startsAt)
    }

    @Test
    fun `pula feriado em excludedDates e encontra proxima aula valida`() {
        val now = LocalDateTime.of(2026, 9, 7, 10, 0) // Segunda (feriado Independência)
        val result = NextClassResolver.resolve(
            slots = listOf(calcMonday, physWednesday),
            now = now,
            excludedDates = setOf(LocalDate.of(2026, 9, 7)),
        )

        assertTrue(result is NextClassResolution.Upcoming)
        val upcoming = result as NextClassResolution.Upcoming
        assertEquals("CD0505", upcoming.slot.courseCode)
        assertFalse(upcoming.isToday)
        assertEquals(LocalDateTime.of(2026, 9, 9, 16, 0), upcoming.startsAt)
    }

    @Test
    fun `respeita janela startDate e endDate da turma e vira fim de semana`() {
        val fridayNight = LocalDateTime.of(2026, 8, 14, 21, 0) // Sexta 21:00
        val result = NextClassResolver.resolve(listOf(calcMonday), fridayNight)

        assertTrue(result is NextClassResolution.Upcoming)
        val upcoming = result as NextClassResolution.Upcoming
        assertEquals(LocalDateTime.of(2026, 8, 17, 14, 0), upcoming.startsAt)

        val afterSemester = LocalDateTime.of(2026, 12, 12, 9, 0)
        assertEquals(NextClassResolution.None, NextClassResolver.resolve(listOf(calcMonday), afterSemester))
    }

    @Test
    fun `retorna None para lista vazia`() {
        val now = LocalDateTime.of(2026, 8, 10, 10, 0)
        assertEquals(NextClassResolution.None, NextClassResolver.resolve(emptyList(), now))
    }

    @Test
    fun `converte dia SIGAA e monta URL do bloco sem barras duplicadas`() {
        assertEquals(DayOfWeek.MONDAY, NextClassResolver.sigaaWeekdayToDayOfWeek(2))
        assertEquals(DayOfWeek.SATURDAY, NextClassResolver.sigaaWeekdayToDayOfWeek(7))
        assertEquals(
            "https://facilita.dev/bloco/?q=919",
            NextClassResolver.buildBlocoUrl("919", "https://facilita.dev/bloco/"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejeita dia SIGAA invalido`() {
        NextClassResolver.sigaaWeekdayToDayOfWeek(1)
    }
}

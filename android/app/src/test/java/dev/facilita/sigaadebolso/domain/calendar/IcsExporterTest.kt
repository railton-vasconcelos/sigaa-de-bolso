package dev.facilita.sigaadebolso.domain.calendar

import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.TimeSlotSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class IcsExporterTest {
    @Test
    fun `formats UNTIL at next UTC day 025959Z so late evening classes are not cut`() {
        val until = IcsExporter.formatUntilUtc(LocalDate.of(2026, 12, 11))
        assertEquals("20261212T025959Z", until)
    }

    @Test
    fun `advances DTSTART when first occurrence falls on holiday and generates valid RFC 5545 CRLF`() {
        val course = CourseSnapshot(
            courseKey = "turma:202",
            idTurma = "202",
            code = "CK0202",
            name = "Compiladores, Teoria; Prática",
            section = "01",
            semester = "2026.2",
            scheduleRaw = "SEG 20:30-22:30",
            slots = listOf(
                TimeSlotSnapshot(
                    weekdaySigaa = 2,
                    startTime = "20:30",
                    endTime = "22:30",
                    durationMinutes = 120,
                ),
            ),
            location = "Bloco 910 - Sala 01",
            blockNumber = "910",
        )

        val ics = IcsExporter.buildIcs(
            courses = listOf(course),
            semesterId = "2026.2",
            semesterStartDate = LocalDate.of(2026, 9, 7), // Segunda-feira (Independência)
            semesterEndDate = LocalDate.of(2026, 12, 11),
            excludedDates = setOf(
                LocalDate.of(2026, 9, 7),
                LocalDate.of(2026, 10, 12),
            ),
            reminderMinutes = 15,
            nowUtc = Instant.parse("2026-08-01T12:00:00Z"),
        )

        assertTrue(ics.contains("\r\n"))
        assertTrue(ics.contains("TZID:America/Fortaleza"))
        assertTrue(ics.contains("DTSTART;TZID=America/Fortaleza:20260914T203000"))
        assertTrue(ics.contains("DTEND;TZID=America/Fortaleza:20260914T223000"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY;UNTIL=20261212T025959Z"))
        assertTrue(ics.contains("EXDATE;TZID=America/Fortaleza:20261012T203000"))
        assertFalse(ics.contains("EXDATE;TZID=America/Fortaleza:20260907T203000"))
        assertTrue(ics.contains("SUMMARY:CK0202 — Compiladores\\, Teoria\\; Prática"))
        assertTrue(ics.contains("https://facilita.dev/bloco/?q=910"))
        assertTrue(ics.contains("TRIGGER:-PT15M"))
    }
}

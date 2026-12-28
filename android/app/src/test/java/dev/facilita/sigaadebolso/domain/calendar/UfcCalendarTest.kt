package dev.facilita.sigaadebolso.domain.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class UfcCalendarTest {
    @Test
    fun `parses bundled calendario-ufc asset and resolves campus scopes and recesses`() {
        val assetFile = File("src/main/assets/calendario-ufc.json")
        assertTrue("asset calendario-ufc.json deve existir", assetFile.exists())

        val data = UfcCalendar.parse(assetFile.readText(Charsets.UTF_8))
        val sem20262 = UfcCalendar.findSemester(data, "2026.2")
        assertNotNull(sem20262)
        assertEquals("2026.2", sem20262!!.id)

        val fortalezaExcluded = UfcCalendar.excludedDatesSet(
            semester = sem20262,
            allowedScopes = setOf("nacional", "ceara", "ufc", "fortaleza"),
        )
        // Feriado municipal de Fortaleza + recesso multi-dia dos Encontros Universitários
        assertTrue(LocalDate.of(2026, 8, 15) in fortalezaExcluded)
        assertTrue(LocalDate.of(2026, 11, 4) in fortalezaExcluded)
        assertTrue(LocalDate.of(2026, 11, 5) in fortalezaExcluded)
        assertTrue(LocalDate.of(2026, 11, 6) in fortalezaExcluded)
        // Feriado municipal de Sobral não deve entrar em Fortaleza
        assertFalse(LocalDate.of(2026, 12, 8) in fortalezaExcluded)
    }
}

package dev.facilita.sigaadebolso.domain.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UfcRulesTest {
    @Test
    fun `calculateAttendanceAllowance calcula folga em horas e dias inteiros (64h, 2h por encontro)`() {
        val ok = UfcRules.calculateAttendanceAllowance(64.0, 2.0, 4.0)
        assertEquals(16.0, ok.maxAbsencesHours, 0.001)
        assertEquals(12.0, ok.remainingHours, 0.001)
        assertEquals(6, ok.remainingMeetings)
        assertEquals(0.25, ok.usedRatio, 0.001)
        assertEquals(TrafficLightStatus.OK, ok.status)

        val warn = UfcRules.calculateAttendanceAllowance(64.0, 2.0, 8.0)
        assertEquals(TrafficLightStatus.WARN, warn.status)
        assertEquals(4, warn.remainingMeetings)

        val danger = UfcRules.calculateAttendanceAllowance(64.0, 2.0, 14.0)
        assertEquals(TrafficLightStatus.DANGER, danger.status)
        assertEquals(2.0, danger.remainingHours, 0.001)
        assertEquals(1, danger.remainingMeetings)
    }

    @Test
    fun `calculateAttendanceAllowance limita usedRatio a 1 e zera saldo acima do limite`() {
        val exceeded = UfcRules.calculateAttendanceAllowance(64.0, 2.0, 20.0)
        assertEquals(0.0, exceeded.remainingHours, 0.001)
        assertEquals(0, exceeded.remainingMeetings)
        assertEquals(1.0, exceeded.usedRatio, 0.001)
        assertEquals(TrafficLightStatus.DANGER, exceeded.status)

        val negativeInput = UfcRules.calculateAttendanceAllowance(64.0, 2.0, -4.0)
        assertEquals(16.0, negativeInput.remainingHours, 0.001)
        assertEquals(8, negativeInput.remainingMeetings)
        assertEquals(TrafficLightStatus.OK, negativeInput.status)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `calculateAttendanceAllowance rejeita carga horaria invalida`() {
        UfcRules.calculateAttendanceAllowance(0.0, 2.0, 0.0)
    }

    @Test
    fun `calculateNeededGrade calcula nota necessaria na proxima prova para media 7`() {
        val res = UfcRules.calculateNeededGrade(listOf(6.0), 2)
        assertEquals(GradeSituation.EM_CURSO, res.situation)
        assertEquals(6.0, res.currentAverage, 0.001)
        assertEquals(8.0, res.neededForDirect!!, 0.001)
        assertNull(res.neededForFinal)
    }

    @Test
    fun `calculateNeededGrade trata lista vazia de notas`() {
        val res = UfcRules.calculateNeededGrade(emptyList(), 2)
        assertEquals(GradeSituation.EM_CURSO, res.situation)
        assertEquals(0.0, res.currentAverage, 0.001)
        assertEquals(7.0, res.neededForDirect!!, 0.001)
    }

    @Test
    fun `calculateNeededGrade aprova direto quando media maior ou igual a 7`() {
        val res = UfcRules.calculateNeededGrade(listOf(7.5, 6.5), 2)
        assertEquals(GradeSituation.APROVADO, res.situation)
        assertEquals(0.0, res.neededForDirect!!, 0.001)
        assertNull(res.neededForFinal)
    }

    @Test
    fun `calculateNeededGrade aplica regra de AF da UFC com piso 4`() {
        val res = UfcRules.calculateNeededGrade(listOf(5.0, 5.0), 2)
        assertEquals(GradeSituation.FINAL, res.situation)
        assertEquals(5.0, res.neededForFinal!!, 0.001)

        val piso = UfcRules.calculateNeededGrade(listOf(6.5, 6.5), 2)
        assertEquals(GradeSituation.FINAL, piso.situation)
        assertEquals(4.0, piso.neededForFinal!!, 0.001)
    }

    @Test
    fun `calculateNeededGrade marca reprovado quando media final menor que 4`() {
        val res = UfcRules.calculateNeededGrade(listOf(3.0, 4.0), 2)
        assertEquals(GradeSituation.REPROVADO, res.situation)
        assertNull(res.neededForDirect)
        assertNull(res.neededForFinal)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `calculateNeededGrade rejeita excesso de notas lancadas`() {
        UfcRules.calculateNeededGrade(listOf(7.0, 8.0, 9.0), 2)
    }
}

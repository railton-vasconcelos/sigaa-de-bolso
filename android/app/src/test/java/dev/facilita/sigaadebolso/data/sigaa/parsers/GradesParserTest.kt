package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.TestFixtures
import dev.facilita.sigaadebolso.domain.rules.GradeSituation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GradesParserTest {
    @Test
    fun `extrai tabelaRelatorio com nota parcial e calcula nota necessaria UFC`() {
        val report = GradesParser.parse(TestFixtures.load("grades.html"))

        assertEquals("CK0101 - ESTRUTURAS DE DADOS", report.courseName)
        assertEquals(2, report.items.size)
        assertEquals("AP1", report.items[0].label)
        assertEquals(6.5, report.items[0].score ?: -1.0, 0.001)
        assertEquals("AP2", report.items[1].label)
        assertNull(report.items[1].score)
        assertEquals(6.5, report.reportedAverage ?: -1.0, 0.001)
        assertNull(report.finalExamScore)
        assertNull(report.finalAverage)
        assertEquals(4, report.absences)
        assertEquals("MATRICULADO", report.situation)

        val needed = report.neededResult
        assertEquals(GradeSituation.EM_CURSO, needed?.situation)
        assertEquals(7.5, needed?.neededForDirect ?: -1.0, 0.001)
    }

    @Test
    fun `calcula AF quando todas as notas foram lancadas e media ficou entre 4 e 7`() {
        val html = """
            <table class="tabelaRelatorio">
              <thead>
                <tr><th>Matrícula</th><th>Discente</th><th>AP1</th><th>AP2</th><th>Média</th><th>AF</th><th>Situação</th></tr>
              </thead>
              <tbody>
                <tr><td>000001</td><td>ALUNO EXEMPLO 01</td><td>5,0</td><td>6,0</td><td>5,5</td><td>--</td><td>FINAL</td></tr>
              </tbody>
            </table>
        """.trimIndent()

        val report = GradesParser.parse(html)
        assertEquals(GradeSituation.FINAL, report.neededResult?.situation)
        assertEquals(5.5, report.neededResult?.currentAverage ?: -1.0, 0.001)
        assertEquals(4.5, report.neededResult?.neededForFinal ?: -1.0, 0.001)
    }

    @Test
    fun `parseia tabelaRelatorio real UFC ignorando caption generico`() {
        val report = GradesParser.parse(TestFixtures.load("ufc_real_grades.html"))

        assertEquals("CB0535 - CÁLCULO II - Turma: 08 (2026.2) - ABERTA", report.courseName)
        assertEquals(3, report.items.size)
        assertEquals(4.0, report.items[0].score ?: -1.0, 0.001)
        assertEquals(0.0, report.items[1].score ?: -1.0, 0.001)
        assertEquals(0.0, report.items[2].score ?: -1.0, 0.001)
        assertNull(report.finalExamScore)
        assertEquals(1.3, report.reportedAverage ?: -1.0, 0.001)
        assertEquals(18, report.absences)
        assertEquals("REP", report.situation)
    }
}

package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.AttendanceStatus
import dev.facilita.sigaadebolso.data.sigaa.TestFixtures
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate

class AttendanceParserTest {
    @Test
    fun `extrai historico de faltas e calcula folga UFC em horas e dias`() {
        val report = AttendanceParser.parse(TestFixtures.load("attendance.html"))

        assertEquals(64.0, report.workloadHours ?: -1.0, 0.001)
        assertEquals(2.0, report.hoursPerMeeting ?: -1.0, 0.001)
        assertEquals(6.0, report.totalAbsencesHours, 0.001)
        assertEquals(16.0, report.maxAbsencesHours ?: -1.0, 0.001)
        assertEquals(5, report.entries.size)

        assertEquals(LocalDate.of(2026, 8, 10), report.entries[0].date)
        assertEquals(AttendanceStatus.PRESENT, report.entries[0].status)
        assertEquals(AttendanceStatus.ABSENT, report.entries[1].status)
        assertEquals(2, report.entries[1].absencesCount)
        assertEquals(AttendanceStatus.JUSTIFIED, report.entries[3].status)

        val allowance = report.allowance
        assertNotNull(allowance)
        assertEquals(10.0, allowance!!.remainingHours, 0.001)
        assertEquals(5, allowance.remainingMeetings)
        assertEquals(TrafficLightStatus.OK, allowance.status)
    }

    @Test
    fun `usa fallback de carga horaria quando HTML nao informa`() {
        val minimalHtml = """
            <table class="listing">
              <thead><tr><th>Data</th><th>Situação</th><th>Faltas</th></tr></thead>
              <tbody>
                <tr><td>10/08/2026</td><td>Falta</td><td>4</td></tr>
              </tbody>
            </table>
        """.trimIndent()

        val report = AttendanceParser.parse(
            html = minimalHtml,
            fallbackWorkloadHours = 32.0,
            fallbackHoursPerMeeting = 2.0,
        )

        assertEquals(4.0, report.totalAbsencesHours, 0.001)
        assertEquals(8.0, report.maxAbsencesHours ?: -1.0, 0.001)
        assertEquals(2, report.allowance?.remainingMeetings)
        assertEquals(TrafficLightStatus.WARN, report.allowance?.status)
    }

    @Test
    fun `parseia mapa de frequencias real UFC 2 colunas e infere carga horaria e encontro`() {
        val report = AttendanceParser.parse(TestFixtures.load("ufc_real_attendance.html"))

        assertEquals(4, report.entries.size)
        assertEquals(AttendanceStatus.PRESENT, report.entries[0].status)
        assertEquals(0, report.entries[0].absencesCount)
        assertEquals(AttendanceStatus.ABSENT, report.entries[1].status)
        assertEquals(2, report.entries[1].absencesCount)

        assertEquals(18.0, report.totalAbsencesHours, 0.001)
        assertEquals(24.0, report.maxAbsencesHours ?: -1.0, 0.001)
        assertEquals(96.0, report.workloadHours ?: -1.0, 0.001)
        assertEquals(2.0, report.hoursPerMeeting ?: -1.0, 0.001)
        assertEquals(6.0, report.allowance?.remainingHours ?: -1.0, 0.001)
        assertEquals(3, report.allowance?.remainingMeetings)
        assertEquals(TrafficLightStatus.WARN, report.allowance?.status)
    }
}

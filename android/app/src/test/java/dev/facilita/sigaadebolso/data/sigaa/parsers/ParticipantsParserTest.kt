package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.ParticipantRole
import dev.facilita.sigaadebolso.data.sigaa.TestFixtures
import org.junit.Assert.assertEquals
import org.junit.Test

class ParticipantsParserTest {
    @Test
    fun `extrai docentes monitores e discentes e permite busca sem acento`() {
        val report = ParticipantsParser.parse(TestFixtures.load("participants.html"))

        assertEquals(1, report.teachers.size)
        assertEquals(ParticipantRole.TEACHER, report.teachers[0].role)
        assertEquals("DOCENTE EXEMPLO 01", report.teachers[0].name)
        assertEquals("000099", report.teachers[0].registration)
        assertEquals("docente.anon01", report.teachers[0].username)
        assertEquals("docente01@anon.ufc.example", report.teachers[0].email)

        assertEquals(1, report.assistants.size)
        assertEquals("MONITOR EXEMPLO 01", report.assistants[0].name)
        assertEquals("000050", report.assistants[0].registration)

        assertEquals(3, report.students.size)
        assertEquals("ALUNO EXEMPLO 01", report.students[0].name)
        assertEquals("CIÊNCIA DA COMPUTAÇÃO", report.students[0].course)
        assertEquals("000002", report.students[1].registration)
        assertEquals("aluna02@anon.ufc.example", report.students[1].email)

        val searchByCourseNoAccent = report.search("ciencia da computacao")
        assertEquals(2, searchByCourseNoAccent.size) // monitor + aluno 01

        val searchByRegistration = report.search("000003")
        assertEquals(1, searchByRegistration.size)
        assertEquals("ALUNO EXEMPLO 03", searchByRegistration[0].name)

        assertEquals(5, report.search("").size)
    }
}

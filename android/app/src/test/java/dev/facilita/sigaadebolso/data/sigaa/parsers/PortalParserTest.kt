package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.TestFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PortalParserTest {
    @Test
    fun `extrai semestre turmas blocos horarios por extenso e compacto`() {
        val portal = PortalParser.parse(TestFixtures.load("portal_discente.html"))

        assertEquals("2026.2", portal.semester)
        assertEquals("ANON_VIEWSTATE_PORTAL", portal.viewState)
        assertEquals(3, portal.courses.size)

        val ed = portal.courses[0]
        assertEquals("90001", ed.idTurma)
        assertEquals("CK0101", ed.code)
        assertEquals("ESTRUTURAS DE DADOS", ed.name)
        assertEquals("910", ed.blockNumber)
        assertEquals(2, ed.slots.size)
        assertEquals(2, ed.slots[0].weekdaySigaa)
        assertEquals("14:00", ed.slots[0].startTime)
        assertEquals("16:00", ed.slots[0].endTime)
        assertEquals(4, ed.slots[1].weekdaySigaa)
        assertEquals("90001", ed.formParams["idTurma"])

        val calc = portal.courses[1]
        assertEquals("CB0535", calc.code)
        assertEquals("924", calc.blockNumber)
        assertEquals(2, calc.slots.size)
        assertEquals(3, calc.slots[0].weekdaySigaa)
        assertEquals("16:00", calc.slots[0].startTime)
        assertEquals("18:00", calc.slots[0].endTime)

        val fis = portal.courses[2]
        assertEquals("922A", fis.blockNumber)
        assertEquals(1, fis.slots.size)
        assertEquals(6, fis.slots[0].weekdaySigaa)
    }

    @Test
    fun `extrai multiplos vinculos de vinculos html`() {
        val bonds = PortalParser.parseBonds(TestFixtures.load("vinculos.html"))

        assertEquals(2, bonds.size)
        assertEquals(0, bonds[0].index)
        assertEquals("000001", bonds[0].registration)
        assertNotNull(bonds[0].formParams["idVinculo"])
        assertEquals("101", bonds[0].formParams["idVinculo"])
        assertEquals("202", bonds[1].formParams["idVinculo"])
    }

    @Test
    fun `extrai semestre real UFC e ignora comunidades virtuais quando turmas-portal esta vazio`() {
        val portal = PortalParser.parse(TestFixtures.load("ufc_real_portal_empty.html"))

        assertEquals("2026.2", portal.semester)
        assertEquals(0, portal.courses.size)
    }
}

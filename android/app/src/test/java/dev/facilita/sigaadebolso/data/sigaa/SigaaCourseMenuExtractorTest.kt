package dev.facilita.sigaadebolso.data.sigaa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SigaaCourseMenuExtractorTest {
    @Test
    fun `extracts jsfcljs CSV and object actions for attendance grades and participants`() {
        val html = """
            <html><body>
              <form id="formMenu" action="/sigaa/ava/index.jsf" method="post">
                <input type="hidden" name="javax.faces.ViewState" value="VS_MENU_1" />
                <a href="#" onclick="jsfcljs(document.forms['formMenu'],'formMenu:menuFreq,formMenu:menuFreq,idTurma,777','');return false">
                  Mapa de Freqüências
                </a>
                <a href="#" onclick="jsfcljs(document.getElementById('formMenu'),{'formMenu:menuNotas':'formMenu:menuNotas','idTurma':'777'},'');return false">
                  Ver Notas
                </a>
                <a href="/sigaa/ava/participantes.jsf?idTurma=777">Participantes</a>
              </form>
            </body></html>
        """.trimIndent()

        val actions = SigaaCourseMenuExtractor.extract(html)
        assertNotNull(actions.attendance)
        assertEquals("777", actions.attendance!!.formParams["idTurma"])
        assertEquals("formMenu:menuFreq", actions.attendance!!.formParams["formMenu:menuFreq"])

        assertNotNull(actions.grades)
        assertEquals("formMenu:menuNotas", actions.grades!!.formParams["formMenu:menuNotas"])

        assertNotNull(actions.participants)
        assertEquals("/sigaa/ava/participantes.jsf?idTurma=777", actions.participants!!.href)
    }
}

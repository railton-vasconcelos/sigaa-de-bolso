package dev.facilita.sigaadebolso.data.sigaa.parsers

import dev.facilita.sigaadebolso.data.sigaa.CourseMaterialType
import dev.facilita.sigaadebolso.data.sigaa.TestFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseInfoParserTest {
    @Test
    fun `extrai cabecalho ementa objetivos noticias e topicos com materiais`() {
        val info = CourseInfoParser.parse(TestFixtures.load("course_info.html"))

        assertEquals("CK0101", info.code)
        assertEquals("ESTRUTURAS DE DADOS", info.name)
        assertTrue(info.syllabus?.contains("árvores balanceadas") == true)
        assertTrue(info.objectives?.contains("complexidade") == true)

        assertEquals(2, info.news.size)
        assertEquals("Aviso sobre AP1", info.news[0].title)
        assertEquals("15/09/2026", info.news[0].date)

        assertEquals(2, info.topics.size)
        assertEquals(2, info.topics[0].materials.size)
        assertEquals(CourseMaterialType.FILE, info.topics[0].materials[0].type)
        assertEquals("501", info.topics[0].materials[0].downloadParams["idArquivo"])
        assertEquals(CourseMaterialType.LINK, info.topics[0].materials[1].type)
        assertEquals("https://example.org/guia-complexidade", info.topics[0].materials[1].url)

        assertEquals(1, info.topics[1].materials.size)
        assertEquals(CourseMaterialType.ASSIGNMENT, info.topics[1].materials[0].type)
        assertEquals("701", info.topics[1].materials[0].downloadParams["idTarefa"])
    }
}

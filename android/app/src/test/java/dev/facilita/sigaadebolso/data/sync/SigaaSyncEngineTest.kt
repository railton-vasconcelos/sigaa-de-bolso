package dev.facilita.sigaadebolso.data.sync

import dev.facilita.sigaadebolso.data.sigaa.SigaaClient
import dev.facilita.sigaadebolso.data.sigaa.SigaaConfig
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseSummary
import dev.facilita.sigaadebolso.data.sigaa.SigaaLoginFlow
import dev.facilita.sigaadebolso.data.sigaa.SigaaPortalData
import dev.facilita.sigaadebolso.data.sigaa.SigaaTimeSlot
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.sync.AcademicChange
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SigaaSyncEngineTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `syncs course tabs detects changes on second run and preserves cache on partial error`() = runTest {
        var secondRun = false
        var failGradesOnSecondRun = false

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val bodyText = request.body.readUtf8()
                return when {
                    bodyText.contains("openCourse") -> MockResponse().setBody(
                        """
                        <html><body>
                          <div id="nomeTurma">CK0101 - ESTRUTURAS DE DADOS</div>
                          <form id="formAva" action="/sigaa/ava/index.jsf" method="post">
                            <input type="hidden" name="javax.faces.ViewState" value="VS_1" />
                            <a href="#" onclick="jsfcljs(document.forms['formAva'],'menuFreq,1,idTurma,101','');return false">Mapa de Freqüências</a>
                            <a href="#" onclick="jsfcljs(document.forms['formAva'],'menuNotas,1,idTurma,101','');return false">Ver Notas</a>
                            <a href="#" onclick="jsfcljs(document.forms['formAva'],'menuPart,1,idTurma,101','');return false">Participantes</a>
                            <div class="topico-aula">
                              <div class="titulo">Aula 01</div>
                              <div class="conteudo"><div class="item">
                                <a href="#" onclick="jsfcljs(document.forms['formAva'],'arq,1','_blank');return false">slides_1.pdf</a>
                              </div></div>
                            </div>
                            ${if (secondRun) """<div class="topico-aula"><div class="titulo">Aula 02</div><div class="conteudo"><div class="item"><a href="#" onclick="jsfcljs(document.forms['formAva'],'arq,2','_blank');return false">tarefa_1.pdf</a></div></div></div>""" else ""}
                          </form>
                        </body></html>
                        """.trimIndent(),
                    )
                    bodyText.contains("menuFreq") -> MockResponse().setBody(
                        """
                        <html><body>
                          <p>Carga Horária: 64h</p>
                          <p>Total de faltas: ${if (secondRun) "4" else "2"}</p>
                          <table class="tabelaRelatorio">
                            <thead><tr><th>Data</th><th>Situação</th></tr></thead>
                            <tbody>
                              <tr><td>10/08/2026</td><td>2 Falta(s)</td></tr>
                            </tbody>
                          </table>
                        </body></html>
                        """.trimIndent(),
                    )
                    bodyText.contains("menuNotas") -> {
                        if (failGradesOnSecondRun) {
                            MockResponse().setResponseCode(500).setBody("")
                        } else {
                            MockResponse().setBody(
                                """
                                <html><body>
                                  <table class="tabelaRelatorio">
                                    <thead><tr><th>Matrícula</th><th>Nome</th><th>AP1</th><th>Média</th></tr></thead>
                                    <tbody><tr><td>000000</td><td>Aluno Fictício</td><td>8,0</td><td>8,0</td></tr></tbody>
                                  </table>
                                </body></html>
                                """.trimIndent(),
                            )
                        }
                    }
                    bodyText.contains("menuPart") -> MockResponse().setBody(
                        """
                        <html><body>
                          <table class="participantes">
                            <thead><tr><th>Docentes</th></tr></thead>
                            <tbody><tr><td><strong>Docente Fictício</strong><br/>SIAPE: 111111</td></tr></tbody>
                          </table>
                        </body></html>
                        """.trimIndent(),
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val fakeStorage = object : CourseStorage {
            var items: List<CourseSnapshot> = emptyList()
            override suspend fun readAll(): List<CourseSnapshot> = items
            override suspend fun replaceAll(courses: List<CourseSnapshot>, semester: String?, syncedAtMillis: Long) {
                items = courses
            }
        }

        val client = SigaaClient(config = SigaaConfig(baseUrl = server.url("/sigaa").toString()))
        val flow = SigaaLoginFlow(client)
        val engine = SigaaSyncEngine(client, flow, fakeStorage) { 1000L }
        val portal = SigaaPortalData(
            semester = "2026.2",
            courses = listOf(
                SigaaCourseSummary(
                    idTurma = "101",
                    code = "CK0101",
                    name = "Estruturas de Dados",
                    section = "01",
                    semester = "2026.2",
                    slots = listOf(SigaaTimeSlot(2, "14:00", "16:00", 120)),
                    formAction = "portais/discente/discente.jsf",
                    formParams = mapOf("openCourse" to "1", "idTurma" to "101"),
                ),
            ),
        )

        val firstOutcome = engine.syncFromPortal(portal)
        assertEquals(1, firstOutcome.courses.size)
        assertEquals(0, firstOutcome.partialFailures)
        assertEquals(8.0, firstOutcome.courses.single().grades?.items?.single()?.score!!, 0.001)
        assertTrue(firstOutcome.changes.isEmpty())

        secondRun = true
        failGradesOnSecondRun = true

        val secondOutcome = engine.syncFromPortal(portal)
        assertEquals(1, secondOutcome.partialFailures)
        // Mantém nota em cache mesmo com HTTP 500 na aba de notas
        assertEquals(8.0, secondOutcome.courses.single().grades?.items?.single()?.score!!, 0.001)
        assertTrue(secondOutcome.changes.any { it is AcademicChange.NewAbsence && it.deltaHours == 2.0 })
        assertTrue(secondOutcome.changes.any { it is AcademicChange.NewMaterial && it.materialTitle == "tarefa_1.pdf" })
    }
}

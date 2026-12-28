package dev.facilita.sigaadebolso.data.sigaa

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import javax.net.ssl.SSLHandshakeException

class SigaaClientAndLoginTest {
    private lateinit var server: MockWebServer
    private lateinit var client: SigaaClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/sigaa").toString().trimEnd('/')
        client = SigaaClient(config = SigaaConfig(baseUrl = baseUrl))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `login HTTP envia ViewState cookies e abre portal diretamente`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Set-Cookie", "JSESSIONID=ANON_COOKIE_01; Path=/sigaa; HttpOnly")
                .setBody(TestFixtures.load("login_page.html")),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/sigaa/portais/discente/discente.jsf"),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(TestFixtures.load("portal_discente.html")),
        )

        val flow = SigaaLoginFlow(client)
        val result = flow.login("usuario.anon", "senha-teste")

        assertTrue(result is SigaaLoginResult.Success)
        val success = result as SigaaLoginResult.Success
        assertEquals("2026.2", success.portal.semester)
        assertEquals(3, success.portal.courses.size)

        val reqLoginPage = server.takeRequest()
        assertEquals("/sigaa/verTelaLogin.do", reqLoginPage.path)

        val reqPost = server.takeRequest()
        assertEquals("POST", reqPost.method)
        assertTrue(reqPost.getHeader("Cookie")?.contains("JSESSIONID=ANON_COOKIE_01") == true)
        assertTrue(reqPost.getHeader("Referer")?.endsWith("/sigaa/verTelaLogin.do") == true)
        val postBody = reqPost.body.readUtf8()
        assertTrue(postBody.contains("javax.faces.ViewState=ANON_VIEWSTATE_LOGIN_01"))
        assertTrue(postBody.contains("width=1920"))
        assertTrue(postBody.contains("height=1080"))
        assertTrue(postBody.contains("user.login=usuario.anon"))
        assertTrue(postBody.contains("user.senha=senha-teste"))

        val reqPortal = server.takeRequest()
        assertEquals("GET", reqPortal.method)
        assertEquals("/sigaa/portais/discente/discente.jsf", reqPortal.path)
        assertTrue(reqPortal.getHeader("Cookie")?.contains("JSESSIONID=ANON_COOKIE_01") == true)
        assertEquals("ANON_VIEWSTATE_PORTAL", client.currentViewState)
    }

    @Test
    fun `login com multiplos vinculos retorna BondSelectionRequired e depois seleciona vinculo`() = runTest {
        server.enqueue(MockResponse().setBody(TestFixtures.load("login_page.html")))
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/sigaa/vinculos.jsf"),
        )
        server.enqueue(MockResponse().setBody(TestFixtures.load("vinculos.html")))
        server.enqueue(MockResponse().setBody(TestFixtures.load("portal_discente.html")))

        val flow = SigaaLoginFlow(client)
        val step1 = flow.login("usuario.anon", "senha-teste")
        assertTrue(step1 is SigaaLoginResult.BondSelectionRequired)

        val bonds = (step1 as SigaaLoginResult.BondSelectionRequired).bonds
        assertEquals(2, bonds.size)
        assertEquals("000001", bonds[0].registration)

        val step2 = flow.selectBond(bonds[0])
        assertTrue(step2 is SigaaLoginResult.Success)
        assertEquals(3, (step2 as SigaaLoginResult.Success).portal.courses.size)

        server.takeRequest() // GET login
        server.takeRequest() // POST login
        server.takeRequest() // GET vinculos
        val selectBondReq = server.takeRequest()
        assertEquals("POST", selectBondReq.method)
        assertTrue(selectBondReq.body.readUtf8().contains("idVinculo=101"))
    }

    @Test
    fun `login com preferredBondIndex seleciona vinculo automaticamente`() = runTest {
        server.enqueue(MockResponse().setBody(TestFixtures.load("login_page.html")))
        server.enqueue(MockResponse().setBody(TestFixtures.load("vinculos.html")))
        server.enqueue(MockResponse().setBody(TestFixtures.load("portal_discente.html")))

        val flow = SigaaLoginFlow(client)
        val result = flow.login("usuario.anon", "senha-teste", preferredBondIndex = 1)

        assertTrue(result is SigaaLoginResult.Success)
        server.takeRequest()
        server.takeRequest()
        val bondReq = server.takeRequest()
        assertTrue(bondReq.body.readUtf8().contains("idVinculo=202"))
    }

    @Test
    fun `login retorna InvalidCredentials quando SIGAA rejeita usuario ou senha`() = runTest {
        server.enqueue(MockResponse().setBody(TestFixtures.load("login_page.html")))
        server.enqueue(MockResponse().setBody(TestFixtures.load("login_error.html")))

        val result = SigaaLoginFlow(client).login("usuario.errado", "senha-errada")

        assertTrue(result is SigaaLoginResult.InvalidCredentials)
        assertTrue((result as SigaaLoginResult.InvalidCredentials).message.contains("inválidos", ignoreCase = true))
    }

    @Test
    fun `login retorna WebViewFallbackRequired quando detecta CAPTCHA e nao ha fallback`() = runTest {
        server.enqueue(MockResponse().setBody(TestFixtures.load("login_captcha.html")))

        val result = SigaaLoginFlow(client).login("usuario.anon", "senha-teste")

        assertTrue(result is SigaaLoginResult.WebViewFallbackRequired)
        assertTrue((result as SigaaLoginResult.WebViewFallbackRequired).reason.contains("CAPTCHA"))
    }

    @Test
    fun `login usa WebViewFallback quando fornecido e importa cookies da sessao`() = runTest {
        server.enqueue(MockResponse().setBody(TestFixtures.load("login_captcha.html")))
        server.enqueue(MockResponse().setBody(TestFixtures.load("portal_discente.html")))

        val fakeFallback = object : SigaaWebViewFallback {
            override suspend fun authenticate(loginUrl: String): SigaaWebViewSessionResult =
                SigaaWebViewSessionResult.Authenticated(
                    cookies = mapOf("JSESSIONID" to "WEBVIEW_SESSION_01"),
                    currentUrl = "/sigaa/portais/discente/discente.jsf",
                )
        }

        val result = SigaaLoginFlow(client, webViewFallback = fakeFallback)
            .login("usuario.anon", "senha-teste")

        assertTrue(result is SigaaLoginResult.Success)
        server.takeRequest() // GET captcha
        val portalReq = server.takeRequest()
        assertTrue(portalReq.getHeader("Cookie")?.contains("JSESSIONID=WEBVIEW_SESSION_01") == true)
    }

    @Test
    fun `cliente bloqueia redirecionamento para host externo e limpa cookies`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Set-Cookie", "JSESSIONID=SHOULD_BE_CLEARED; Path=/sigaa")
                .setBody(TestFixtures.load("login_page.html")),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "https://evil.example/steal"),
        )

        val result = SigaaLoginFlow(client).login("usuario.anon", "senha-teste")

        assertTrue(result is SigaaLoginResult.Error)
        assertTrue(client.cookieJar.snapshot().isEmpty())
    }

    @Test
    fun `openCourse envia parametros da turma e ViewState atual`() = runTest {
        server.enqueue(MockResponse().setBody(TestFixtures.load("portal_discente.html")))
        server.enqueue(MockResponse().setBody(TestFixtures.load("course_info.html")))

        val portalResp = client.get("/sigaa/portais/discente/discente.jsf")
        val course = dev.facilita.sigaadebolso.data.sigaa.parsers.PortalParser
            .parse(portalResp.body)
            .courses
            .first()

        val html = SigaaLoginFlow(client).openCourse(course)
        assertTrue(html.contains("CK0101"))

        server.takeRequest()
        val reqOpen = server.takeRequest()
        assertEquals("POST", reqOpen.method)
        val body = reqOpen.body.readUtf8()
        assertTrue(body.contains("idTurma=90001"))
        assertTrue(body.contains("javax.faces.ViewState=ANON_VIEWSTATE_PORTAL"))
    }

    @Test
    fun `cliente faz retry automatico apos falha transitoria de socket`() = runTest {
        val retryClient = SigaaClient(
            config = SigaaConfig(
                baseUrl = server.url("/sigaa").toString().trimEnd('/'),
                maxConnectRetries = 2,
                retryBaseDelayMillis = 0L,
            ),
        )
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        server.enqueue(MockResponse().setResponseCode(200).setBody(TestFixtures.load("login_page.html")))

        val response = retryClient.get("/sigaa/verTelaLogin.do")

        assertEquals(200, response.statusCode)
        assertTrue(response.body.contains("user.login"))
    }

    @Test
    fun `resolveSameHostUrl faz upgrade de http para https no mesmo host quando baseUrl e https`() {
        val httpsClient = SigaaClient(config = SigaaConfig(baseUrl = "https://si3.ufc.br/sigaa"))

        val upgraded = httpsClient.resolveSameHostUrl("http://si3.ufc.br/sigaa/portais/discente/discente.jsf")

        assertEquals("https://si3.ufc.br/sigaa/portais/discente/discente.jsf", upgraded.toString())
    }

    @Test
    fun `describeNetworkError classifica SSL, timeout, DNS e politica de rede`() {
        assertTrue(SigaaLoginFlow.describeNetworkError(SSLHandshakeException("pkix")).contains("certificado/TLS"))
        assertTrue(SigaaLoginFlow.describeNetworkError(SocketTimeoutException("timed out")).contains("timeout"))
        assertTrue(SigaaLoginFlow.describeNetworkError(UnknownHostException("no host")).contains("DNS"))
        assertTrue(SigaaLoginFlow.describeNetworkError(ConnectException("refused")).contains("recusou ou derrubou"))
        assertTrue(SigaaLoginFlow.describeNetworkError(UnknownServiceException("CLEARTEXT")).contains("política de rede"))
    }

    @Test
    fun `extractJsfCljsParams suporta formato objeto JS e formato CSV`() {
        val objectParams = SigaaHtmlUtils.extractJsfCljsParams(
            "jsfcljs(document.forms['f'],{'idTurma':'123','form':'f'},'_blank')",
        )
        assertEquals(mapOf("idTurma" to "123", "form" to "f"), objectParams)

        val csvParams = SigaaHtmlUtils.extractJsfCljsParams(
            "jsfcljs(document.forms['f'],'idTurma,123,form,f','_blank')",
        )
        assertEquals(mapOf("idTurma" to "123", "form" to "f"), csvParams)
    }
}

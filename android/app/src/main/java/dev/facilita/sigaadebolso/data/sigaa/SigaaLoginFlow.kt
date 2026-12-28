package dev.facilita.sigaadebolso.data.sigaa

import dev.facilita.sigaadebolso.data.local.LastCrashStore
import dev.facilita.sigaadebolso.data.sigaa.parsers.PortalParser
import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import javax.net.ssl.SSLException

sealed interface SigaaWebViewSessionResult {
    data class Authenticated(
        val cookies: Map<String, String>,
        val currentUrl: String,
    ) : SigaaWebViewSessionResult

    data object Cancelled : SigaaWebViewSessionResult
    data class Failed(val message: String) : SigaaWebViewSessionResult
}

/**
 * Contrato para fallback de login em WebView local isolada (usado apenas se o SIGAA exibir CAPTCHA
 * ou alterar o fluxo HTTP/JSF). A implementação Compose/WebView entra no Marco 5.
 */
interface SigaaWebViewFallback {
    suspend fun authenticate(loginUrl: String): SigaaWebViewSessionResult
}

sealed interface SigaaLoginResult {
    data class Success(
        val portal: SigaaPortalData,
        val portalHtml: String,
    ) : SigaaLoginResult

    data class BondSelectionRequired(
        val bonds: List<SigaaBond>,
        val pageHtml: String,
    ) : SigaaLoginResult

    data class InvalidCredentials(val message: String) : SigaaLoginResult

    data class WebViewFallbackRequired(
        val reason: String,
        val targetUrl: String,
    ) : SigaaLoginResult

    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : SigaaLoginResult
}

/**
 * Orquestra o fluxo de login direto no SIGAA/UFC:
 * 1) GET verTelaLogin.do -> extrai action + hidden fields + javax.faces.ViewState.
 * 2) POST credenciais (se não houver CAPTCHA).
 * 3) Trata múltiplos vínculos (vinculos.jsf), portal direto, erro de credencial ou fallback WebView.
 */
class SigaaLoginFlow(
    private val client: SigaaClient,
    private val webViewFallback: SigaaWebViewFallback? = null,
) {
    private val loginUrl: String
        get() = "${client.config.baseUrl.trimEnd('/')}/verTelaLogin.do"

    suspend fun login(
        username: String,
        password: String,
        preferredBondIndex: Int? = null,
    ): SigaaLoginResult {
        if (username.isBlank() || password.isEmpty()) {
            return SigaaLoginResult.InvalidCredentials("Informe usuário e senha do SIGAA.")
        }

        return try {
            client.clearSession()
            val loginPageResponse = client.get(loginUrl)
            val loginDoc = Jsoup.parse(loginPageResponse.body, loginPageResponse.finalUrl)

            if (SigaaHtmlUtils.hasCaptcha(loginDoc)) {
                return handleWebViewFallback(
                    reason = "SIGAA solicitou CAPTCHA na tela de login.",
                    targetUrl = loginPageResponse.finalUrl,
                    preferredBondIndex = preferredBondIndex,
                )
            }

            val loginForm = loginDoc.selectFirst("form:has(input[name=user.login])")
                ?: loginDoc.selectFirst("form[name=loginForm]")
                ?: return handleWebViewFallback(
                    reason = "Formulário de login JSF não encontrado no HTML retornado.",
                    targetUrl = loginPageResponse.finalUrl,
                    preferredBondIndex = preferredBondIndex,
                )

            val (action, hiddenFields) = SigaaHtmlUtils.extractFormActionAndHiddenFields(loginForm)
            val formFields = linkedMapOf<String, String>()
            formFields.putAll(hiddenFields)
            if (formFields["width"].isNullOrBlank() || formFields["width"] == "0") {
                formFields["width"] = "1080"
            }
            if (formFields["height"].isNullOrBlank() || formFields["height"] == "0") {
                formFields["height"] = "2400"
            }
            formFields["user.login"] = username.trim()
            formFields["user.senha"] = password
            formFields.putIfAbsent("entrar", "Entrar")

            val postTarget = action ?: DEFAULT_LOGIN_ACTION
            val authResponse = client.postForm(postTarget, formFields, includeViewState = true)
            interpretAuthenticatedResponse(authResponse, preferredBondIndex)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: SigaaSecurityException) {
            SigaaLoginResult.Error(ex.message ?: "Host externo bloqueado por segurança.", ex)
        } catch (ex: IOException) {
            SigaaLoginResult.Error(describeNetworkError(ex), ex)
        } catch (ex: Exception) {
            SigaaLoginResult.Error(
                "Erro inesperado no login do SIGAA (${ex.javaClass.simpleName}: ${ex.message?.take(120) ?: "sem detalhes"}).",
                ex,
            )
        } catch (ex: Throwable) {
            SigaaLoginResult.Error(
                "Erro interno no login: ${LastCrashStore.formatCrashSummary(ex)}",
                ex,
            )
        }
    }

    suspend fun selectBond(bond: SigaaBond): SigaaLoginResult {
        return try {
            val response = when {
                bond.formParams.isNotEmpty() -> {
                    val target = bond.formAction ?: DEFAULT_VINCULOS_ACTION
                    client.postForm(target, bond.formParams, includeViewState = true)
                }
                !bond.href.isNullOrBlank() -> client.get(bond.href)
                else -> return SigaaLoginResult.Error("Vínculo sem ação/link válido.")
            }
            interpretAuthenticatedResponse(response, preferredBondIndex = null)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: SigaaSecurityException) {
            SigaaLoginResult.Error(ex.message ?: "Host externo bloqueado por segurança.", ex)
        } catch (ex: IOException) {
            SigaaLoginResult.Error(describeNetworkError(ex), ex)
        } catch (ex: Exception) {
            SigaaLoginResult.Error(
                "Erro ao selecionar vínculo (${ex.javaClass.simpleName}: ${ex.message?.take(120) ?: "sem detalhes"}).",
                ex,
            )
        } catch (ex: Throwable) {
            SigaaLoginResult.Error(
                "Erro interno ao selecionar vínculo: ${LastCrashStore.formatCrashSummary(ex)}",
                ex,
            )
        }
    }

    suspend fun openCourse(course: SigaaCourseSummary): String {
        val target = course.formAction ?: DEFAULT_PORTAL_ACTION
        val params = LinkedHashMap<String, String>(course.formParams)
        if (!course.idTurma.isNullOrBlank()) {
            params.putIfAbsent("idTurma", course.idTurma)
        }
        val response = client.postForm(target, params, includeViewState = true)
        return response.body
    }

    private suspend fun interpretAuthenticatedResponse(
        response: SigaaHttpResponse,
        preferredBondIndex: Int?,
    ): SigaaLoginResult {
        val doc = Jsoup.parse(response.body, response.finalUrl)

        if (SigaaHtmlUtils.isLoginPage(doc, response.finalUrl)) {
            if (SigaaHtmlUtils.hasCaptcha(doc)) {
                return handleWebViewFallback(
                    reason = "SIGAA exibiu verificação CAPTCHA após envio do login.",
                    targetUrl = loginUrl,
                    preferredBondIndex = preferredBondIndex,
                )
            }
            val loginError = SigaaHtmlUtils.detectLoginError(doc)
            if (!loginError.isNullOrBlank()) {
                return SigaaLoginResult.InvalidCredentials(loginError)
            }
            return handleWebViewFallback(
                reason = "Login HTTP não concluiu — possível mudança no fluxo do SIGAA.",
                targetUrl = loginUrl,
                preferredBondIndex = preferredBondIndex,
            )
        }

        if (SigaaHtmlUtils.isBondSelectionPage(doc, response.finalUrl)) {
            val bonds = PortalParser.parseBonds(response.body)
            if (bonds.isEmpty()) {
                return SigaaLoginResult.Error("Tela de vínculos detectada, mas nenhum vínculo foi extraído.")
            }
            val preferred = preferredBondIndex?.let { idx -> bonds.firstOrNull { it.index == idx } }
            return if (preferred != null) {
                selectBond(preferred)
            } else {
                SigaaLoginResult.BondSelectionRequired(bonds = bonds, pageHtml = response.body)
            }
        }

        val portal = PortalParser.parse(response.body)
        return SigaaLoginResult.Success(portal = portal, portalHtml = response.body)
    }

    private suspend fun handleWebViewFallback(
        reason: String,
        targetUrl: String,
        preferredBondIndex: Int?,
    ): SigaaLoginResult {
        val fallback = webViewFallback
            ?: return SigaaLoginResult.WebViewFallbackRequired(reason = reason, targetUrl = targetUrl)

        return when (val result = fallback.authenticate(targetUrl)) {
            is SigaaWebViewSessionResult.Authenticated -> {
                client.importSessionCookies(result.cookies)
                val response = client.get(result.currentUrl)
                interpretAuthenticatedResponse(response, preferredBondIndex = preferredBondIndex)
            }
            is SigaaWebViewSessionResult.Cancelled ->
                SigaaLoginResult.WebViewFallbackRequired(
                    reason = "Autenticação via WebView cancelada pelo usuário.",
                    targetUrl = targetUrl,
                )
            is SigaaWebViewSessionResult.Failed ->
                SigaaLoginResult.Error(result.message)
        }
    }

    companion object {
        private const val DEFAULT_LOGIN_ACTION = "logar.do?dispatch=logOn"
        private const val DEFAULT_VINCULOS_ACTION = "vinculos.jsf"
        private const val DEFAULT_PORTAL_ACTION = "portais/discente/discente.jsf"

        internal fun describeNetworkError(ex: IOException): String = when (ex) {
            is SSLException ->
                "Erro de certificado/TLS ao conectar ao si3.ufc.br (${ex.javaClass.simpleName}). Tente também entrar pela WebView."
            is SocketTimeoutException ->
                "O servidor si3.ufc.br demorou para responder (timeout). Tente novamente em instantes."
            is UnknownHostException ->
                "Não foi possível localizar si3.ufc.br (DNS). Verifique sua conexão."
            is ConnectException ->
                "O servidor si3.ufc.br recusou ou derrubou a conexão. Tente novamente."
            is UnknownServiceException ->
                "Conexão bloqueada pela política de rede (${ex.message ?: "cleartext"})."
            else ->
                "Falha de rede com si3.ufc.br (${ex.javaClass.simpleName}: ${ex.message?.take(100) ?: "sem detalhes"})."
        }
    }
}

package dev.facilita.sigaadebolso.data.sigaa

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class SigaaHttpResponse(
    val statusCode: Int,
    val finalUrl: String,
    val body: String,
    val viewState: String?,
)

class SigaaSecurityException(message: String) : SecurityException(message)

/**
 * Cliente HTTP direto para o SIGAA/UFC usando OkHttp 4 + CookieJar em memória + rastreio de ViewState.
 * Segue redirects manualmente garantindo que credenciais e cookies nunca saiam do host configurado.
 */
class SigaaClient(
    val config: SigaaConfig = SigaaConfig(),
    val cookieJar: SigaaCookieJar = SigaaCookieJar(),
    httpClient: OkHttpClient? = null,
) {
    private val baseHttpUrl: HttpUrl = config.baseUrl.trimEnd('/').let { "$it/" }.toHttpUrl()
    private val allowedHost: String = baseHttpUrl.host.lowercase()
    private val viewStateRef = AtomicReference<String?>(null)

    private val client: OkHttpClient = (httpClient ?: OkHttpClient.Builder()
        .connectTimeout(config.connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(config.readTimeoutSeconds, TimeUnit.SECONDS)
        .build())
        .newBuilder()
        .cookieJar(cookieJar)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    val currentViewState: String?
        get() = viewStateRef.get()

    suspend fun get(pathOrUrl: String): SigaaHttpResponse = withContext(Dispatchers.IO) {
        val target = resolveSameHostUrl(pathOrUrl)
        val request = Request.Builder()
            .url(target)
            .header("User-Agent", config.userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9")
            .get()
            .build()
        executeWithSafeRedirects(request)
    }

    suspend fun postForm(
        pathOrUrl: String,
        formFields: Map<String, String>,
        includeViewState: Boolean = true,
    ): SigaaHttpResponse = withContext(Dispatchers.IO) {
        val target = resolveSameHostUrl(pathOrUrl)
        val bodyBuilder = FormBody.Builder(Charsets.UTF_8)
        for ((key, value) in formFields) {
            bodyBuilder.add(key, value)
        }
        if (includeViewState && !formFields.containsKey(VIEW_STATE_FIELD)) {
            val viewState = viewStateRef.get()
            if (!viewState.isNullOrBlank()) {
                bodyBuilder.add(VIEW_STATE_FIELD, viewState)
            }
        }
        val request = Request.Builder()
            .url(target)
            .header("User-Agent", config.userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9")
            .header("Origin", "${baseHttpUrl.scheme}://${baseHttpUrl.host}${portSuffix(baseHttpUrl)}")
            .post(bodyBuilder.build())
            .build()
        executeWithSafeRedirects(request)
    }

    fun importSessionCookies(rawCookies: Map<String, String>) {
        cookieJar.importCookies(baseHttpUrl, rawCookies)
    }

    fun clearSession() {
        cookieJar.clear()
        viewStateRef.set(null)
    }

    fun resolveSameHostUrl(pathOrUrl: String): HttpUrl {
        val resolved = when {
            pathOrUrl.startsWith("http://", ignoreCase = true) ||
                pathOrUrl.startsWith("https://", ignoreCase = true) -> pathOrUrl.toHttpUrl()
            pathOrUrl.startsWith("/") -> baseHttpUrl.newBuilder()
                .encodedPath(pathOrUrl.substringBefore('?'))
                .encodedQuery(pathOrUrl.substringAfter('?', "").takeIf { it.isNotEmpty() })
                .build()
            else -> baseHttpUrl.resolve(pathOrUrl)
                ?: throw IllegalArgumentException("URL inválida para o SIGAA: $pathOrUrl")
        }
        if (resolved.host.lowercase() != allowedHost) {
            throw SigaaSecurityException(
                "Bloqueado acesso fora do host permitido ($allowedHost): ${resolved.host}",
            )
        }
        return resolved
    }

    private fun executeWithSafeRedirects(initialRequest: Request): SigaaHttpResponse {
        var currentRequest = initialRequest
        var redirects = 0

        while (true) {
            var nextRequest: Request? = null
            var finalResponse: SigaaHttpResponse? = null

            client.newCall(currentRequest).execute().use { response ->
                val code = response.code
                val location = response.header("Location")
                if (code in REDIRECT_CODES && !location.isNullOrBlank()) {
                    if (redirects >= config.maxRedirects) {
                        throw IOException("Limite de redirecionamentos excedido ($redirects).")
                    }
                    redirects += 1
                    val nextUrl = currentRequest.url.resolve(location)
                        ?: throw IOException("Cabeçalho Location inválido: $location")
                    if (nextUrl.host.lowercase() != allowedHost) {
                        clearSession()
                        throw SigaaSecurityException(
                            "Redirecionamento bloqueado para host externo: ${nextUrl.host}",
                        )
                    }
                    // Segue padrão HTTP de navegadores: 301/302/303 viram GET para não reenviar senha/form.
                    val nextRequestBuilder = Request.Builder()
                        .url(nextUrl)
                        .header("User-Agent", config.userAgent)
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        .header("Accept-Language", "pt-BR,pt;q=0.9")

                    if (code == 307 || code == 308) {
                        val originalBody = currentRequest.body
                        if (originalBody != null) {
                            nextRequestBuilder.method(currentRequest.method, originalBody)
                        } else {
                            nextRequestBuilder.get()
                        }
                    } else {
                        nextRequestBuilder.get()
                    }
                    nextRequest = nextRequestBuilder.build()
                } else {
                    val html = response.body?.string().orEmpty()
                    val extractedViewState = SigaaHtmlUtils.extractViewState(html)
                    if (!extractedViewState.isNullOrBlank()) {
                        viewStateRef.set(extractedViewState)
                    }
                    finalResponse = SigaaHttpResponse(
                        statusCode = code,
                        finalUrl = response.request.url.toString(),
                        body = html,
                        viewState = extractedViewState,
                    )
                }
            }

            if (finalResponse != null) {
                return finalResponse!!
            }
            currentRequest = nextRequest!!
        }
    }

    private fun portSuffix(url: HttpUrl): String {
        val isDefault = (url.scheme == "https" && url.port == 443) || (url.scheme == "http" && url.port == 80)
        return if (isDefault) "" else ":${url.port}"
    }

    companion object {
        const val VIEW_STATE_FIELD = "javax.faces.ViewState"
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        fun extractViewState(html: String): String? = SigaaHtmlUtils.extractViewState(html)
    }
}

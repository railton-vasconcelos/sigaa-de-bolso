package dev.facilita.sigaadebolso.data.sigaa

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException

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
    private val lastUrlRef = AtomicReference<String?>(null)

    private val client: OkHttpClient = (httpClient ?: OkHttpClient.Builder()
        .connectTimeout(config.connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(config.readTimeoutSeconds, TimeUnit.SECONDS)
        .protocols(listOf(Protocol.HTTP_1_1))
        .retryOnConnectionFailure(true)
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
        val requestBuilder = Request.Builder()
            .url(target)
            .header("User-Agent", config.userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9")
            .get()
        lastUrlRef.get()?.takeIf { it.isNotBlank() }?.let { referer ->
            requestBuilder.header("Referer", referer)
        }
        executeWithSafeRedirects(requestBuilder.build())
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
            .header("Referer", lastUrlRef.get() ?: baseHttpUrl.toString())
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
        lastUrlRef.set(null)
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
        return upgradeSameHostSchemeIfNeeded(resolved)
    }

    private fun upgradeSameHostSchemeIfNeeded(url: HttpUrl): HttpUrl {
        if (baseHttpUrl.isHttps &&
            url.host.equals(allowedHost, ignoreCase = true) &&
            !url.isHttps &&
            url.port == 80
        ) {
            return url.newBuilder().scheme("https").port(443).build()
        }
        return url
    }

    private fun executeWithTransientRetry(request: Request): Response {
        val maxAttempts = 1 + config.maxConnectRetries.coerceAtLeast(0)
        var lastError: IOException? = null
        for (attempt in 1..maxAttempts) {
            try {
                return client.newCall(request).execute()
            } catch (ex: SSLException) {
                throw ex
            } catch (ex: IOException) {
                val isTransient = ex is SocketTimeoutException ||
                    ex is ConnectException ||
                    ex is SocketException ||
                    ex is EOFException
                if (!isTransient || attempt >= maxAttempts) {
                    throw ex
                }
                lastError = ex
                val delayMillis = config.retryBaseDelayMillis * attempt
                if (delayMillis > 0L) {
                    try {
                        Thread.sleep(delayMillis)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw ex
                    }
                }
            }
        }
        throw lastError ?: IOException("Falha transitória ao conectar com $allowedHost.")
    }

    private fun executeWithSafeRedirects(initialRequest: Request): SigaaHttpResponse {
        var currentRequest = initialRequest
        var redirects = 0

        while (true) {
            var nextRequest: Request? = null
            var finalResponse: SigaaHttpResponse? = null

            executeWithTransientRetry(currentRequest).use { response ->
                val code = response.code
                val location = response.header("Location")
                if (code in REDIRECT_CODES && !location.isNullOrBlank()) {
                    if (redirects >= config.maxRedirects) {
                        throw IOException("Limite de redirecionamentos excedido ($redirects).")
                    }
                    redirects += 1
                    val resolvedNext = currentRequest.url.resolve(location)
                        ?: throw IOException("Cabeçalho Location inválido: $location")
                    if (resolvedNext.host.lowercase() != allowedHost) {
                        clearSession()
                        throw SigaaSecurityException(
                            "Redirecionamento bloqueado para host externo: ${resolvedNext.host}",
                        )
                    }
                    val nextUrl = upgradeSameHostSchemeIfNeeded(resolvedNext)
                    // Segue padrão HTTP de navegadores: 301/302/303 viram GET para não reenviar senha/form.
                    val nextRequestBuilder = Request.Builder()
                        .url(nextUrl)
                        .header("User-Agent", config.userAgent)
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        .header("Accept-Language", "pt-BR,pt;q=0.9")
                        .header("Referer", currentRequest.url.toString())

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
                    val resolvedFinalUrl = response.request.url.toString()
                    lastUrlRef.set(resolvedFinalUrl)
                    finalResponse = SigaaHttpResponse(
                        statusCode = code,
                        finalUrl = resolvedFinalUrl,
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

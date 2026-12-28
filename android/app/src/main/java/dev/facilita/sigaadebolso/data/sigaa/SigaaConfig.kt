package dev.facilita.sigaadebolso.data.sigaa

/**
 * Configuração do cliente direto para o SIGAA/UFC (zero proxy/servidor próprio).
 * baseUrl pode ser sobrescrita nos testes JVM com MockWebServer.
 */
data class SigaaConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val connectTimeoutSeconds: Long = 6L,
    val readTimeoutSeconds: Long = 30L,
    val maxRedirects: Int = 8,
    val maxConnectRetries: Int = 4,
    val retryBaseDelayMillis: Long = 250L,
    val userAgent: String = DEFAULT_USER_AGENT,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://si3.ufc.br/sigaa"
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}

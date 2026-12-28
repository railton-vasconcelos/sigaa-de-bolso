package dev.facilita.sigaadebolso.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Fallback local isolado em WebView para quando o si3.ufc.br exibir CAPTCHA ou alterar o fluxo HTML/JSF.
 * - Bloqueia navegação principal fora do host permitido (si3.ufc.br).
 * - Desativa acesso a arquivos/conteúdo local e mixed content.
 * - Copia apenas os cookies da sessão para o SigaaCookieJar em memória e limpa o CookieManager ao fechar.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SigaaWebViewDialog(
    initialUrl: String,
    allowedBaseUrl: String,
    onAuthenticated: (cookies: Map<String, String>, currentUrl: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = InstrumentoThemeTokens.colors
    val allowedHost = remember(allowedBaseUrl) {
        allowedBaseUrl.toHttpUrlOrNull()?.host?.lowercase() ?: "si3.ufc.br"
    }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var isLoading by remember { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var didHandOff by remember { mutableStateOf(false) }

    fun handOffIfPossible(targetUrl: String) {
        if (didHandOff) return
        val cookies = parseCookieHeader(CookieManager.getInstance().getCookie(allowedBaseUrl))
        if (cookies.isEmpty()) return
        didHandOff = true
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        onAuthenticated(cookies, targetUrl)
    }

    Dialog(
        onDismissRequest = {
            CookieManager.getInstance().removeAllCookies(null)
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .safeDrawingPadding(),
            color = colors.bg,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = {
                                CookieManager.getInstance().removeAllCookies(null)
                                onDismiss()
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = InstrumentoIcons.Close,
                                contentDescription = "Fechar navegador",
                                tint = colors.text,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Login isolado · $allowedHost",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.text,
                            )
                            Text(
                                text = "Sessão local · cookies apagados após importar",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                            )
                        }
                        InstrumentoPrimaryButton(
                            text = "Usar sessão",
                            onClick = { handOffIfPossible(currentUrl) },
                        )
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.accent,
                        trackColor = colors.surfaceMuted,
                    )
                }

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, false)

                            settings.javaScriptEnabled = true // Necessário para JSF/CAPTCHA oficial do SIGAA.
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.setSupportMultipleWindows(false)
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.cacheMode = WebSettings.LOAD_NO_CACHE

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val url = request?.url ?: return true
                                    val host = url.host?.lowercase().orEmpty()
                                    // Bloqueia navegação principal fora do host oficial do SIGAA.
                                    if (request.isForMainFrame && host != allowedHost) {
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?,
                                ) {
                                    isLoading = true
                                    if (!url.isNullOrBlank()) currentUrl = url
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    val finishedUrl = url ?: return
                                    currentUrl = finishedUrl
                                    if (finishedUrl.contains("portais/discente/discente.jsf", ignoreCase = true)) {
                                        handOffIfPossible(finishedUrl)
                                    }
                                }
                            }
                            loadUrl(initialUrl)
                            webViewRef = this
                        }
                    },
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surfaceElevated,
                    shape = RoundedCornerShape(0.dp),
                ) {
                    Text(
                        text = currentUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                clearCache(true)
                clearHistory()
                destroy()
            }
            webViewRef = null
            if (!didHandOff) {
                CookieManager.getInstance().removeAllCookies(null)
            }
        }
    }
}

private fun parseCookieHeader(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    val result = linkedMapOf<String, String>()
    for (part in raw.split(';')) {
        val idx = part.indexOf('=')
        if (idx <= 0) continue
        val key = part.substring(0, idx).trim()
        val value = part.substring(idx + 1).trim()
        if (key.isNotEmpty()) {
            result[key] = value
        }
    }
    return result
}

package dev.facilita.sigaadebolso.data.sigaa

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * CookieJar estritamente em memória e thread-safe para sessões do SIGAA.
 * Cookies nunca são persistidos em disco.
 */
class SigaaCookieJar(
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : CookieJar {

    private val lock = Any()
    private val store = mutableListOf<Cookie>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val now = clockMillis()
        synchronized(lock) {
            store.removeAll { it.expiresAt < now }
            for (incoming in cookies) {
                store.removeAll { existing ->
                    existing.name == incoming.name &&
                        existing.domain == incoming.domain &&
                        existing.path == incoming.path
                }
                if (incoming.expiresAt >= now) {
                    store.add(incoming)
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = clockMillis()
        return synchronized(lock) {
            store.removeAll { it.expiresAt < now }
            store.filter { it.matches(url) }
        }
    }

    fun importCookies(url: HttpUrl, rawCookies: Map<String, String>) {
        if (rawCookies.isEmpty()) return
        val built = rawCookies.entries.mapNotNull { (name, value) ->
            Cookie.Builder()
                .name(name)
                .value(value)
                .domain(url.host)
                .path("/")
                .apply {
                    if (url.isHttps) secure()
                }
                .httpOnly()
                .build()
        }
        saveFromResponse(url, built)
    }

    fun clear() {
        synchronized(lock) {
            store.clear()
        }
    }

    fun snapshot(): List<Cookie> = synchronized(lock) {
        val now = clockMillis()
        store.removeAll { it.expiresAt < now }
        store.toList()
    }
}

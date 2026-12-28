package dev.facilita.sigaadebolso.data.calendar

import android.content.Context
import dev.facilita.sigaadebolso.data.local.CalendarSnapshotEntity
import dev.facilita.sigaadebolso.data.local.SigaaDao
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendar
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendarData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Carrega o calendário oficial da UFC embutido em assets/calendario-ufc.json
 * e permite atualização opcional via JSON estático público (GET somente leitura, zero cookie/auth).
 */
class UfcCalendarRepository(
    private val context: Context,
    private val dao: SigaaDao,
    private val publicJsonUrl: String = DEFAULT_PUBLIC_CALENDAR_URL,
) {
    private val staticClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun loadBestAvailable(): UfcCalendarData = withContext(Dispatchers.IO) {
        val cached = dao.getCalendarCache()
        if (cached != null) {
            runCatching { UfcCalendar.parse(cached.rawJson) }.getOrNull()?.let { return@withContext it }
        }
        loadBundledAsset()
    }

    suspend fun refreshFromPublicStaticJson(): Result<UfcCalendarData> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(publicJsonUrl)
                .header("Accept", "application/json")
                .get()
                .build()
            staticClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Falha HTTP ${response.code} ao baixar calendário UFC."))
                }
                val body = response.body?.string().orEmpty()
                val parsed = UfcCalendar.parse(body)
                if (parsed.semesters.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Calendário recebido está vazio."))
                }
                dao.upsertCalendarCache(
                    CalendarSnapshotEntity(
                        rawJson = body,
                        fetchedAtMillis = System.currentTimeMillis(),
                    ),
                )
                Result.success(parsed)
            }
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    private fun loadBundledAsset(): UfcCalendarData {
        val raw = context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return UfcCalendar.parse(raw)
    }

    companion object {
        const val ASSET_NAME = "calendario-ufc.json"
        const val DEFAULT_PUBLIC_CALENDAR_URL = "https://facilita.dev/agenda/calendario-ufc.json"
    }
}

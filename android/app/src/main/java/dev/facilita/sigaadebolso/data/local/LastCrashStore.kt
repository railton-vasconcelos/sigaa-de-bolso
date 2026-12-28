package dev.facilita.sigaadebolso.data.local

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captura local e offline do último crash não-tratado (zero telemetria, zero envio pela rede).
 * Permite exibir um resumo técnico curto na tela de login caso o app feche inesperadamente.
 */
object LastCrashStore {
    private const val PREFS_NAME = "sigaa_last_crash"
    private const val KEY_SUMMARY = "last_crash_summary"
    private const val MAX_SUMMARY_LENGTH = 350

    private val installed = AtomicBoolean(false)

    fun installGlobalHandler(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val summary = formatCrashSummary(throwable)
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_SUMMARY, summary)
                    .commit()
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun read(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SUMMARY, null)
            ?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SUMMARY)
            .apply()
    }

    fun formatCrashSummary(throwable: Throwable): String {
        val root = generateSequence(throwable) { current ->
            val next = current.cause
            if (next === current) null else next
        }.last()

        val name = root.javaClass.simpleName.ifBlank { root.javaClass.name }
        val message = root.message
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(140)
            ?.takeIf { it.isNotEmpty() }
            ?: "sem detalhes"

        val relevantFrame = generateSequence(throwable) { current ->
            val next = current.cause
            if (next === current) null else next
        }
            .flatMap { it.stackTrace.asSequence() }
            .firstOrNull { it.className.startsWith("dev.facilita.sigaadebolso") }
            ?: root.stackTrace.firstOrNull()

        val location = relevantFrame?.let { frame ->
            val shortClass = frame.className.substringAfterLast('.')
            " | at $shortClass.${frame.methodName}:${frame.lineNumber}"
        }.orEmpty()

        return "$name: $message$location".take(MAX_SUMMARY_LENGTH)
    }
}

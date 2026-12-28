package dev.facilita.sigaadebolso.widget

import android.content.Context
import android.content.SharedPreferences

/**
 * Contrato simples para mapear cada instância de widget (appWidgetId)
 * para uma cadeira (courseKey), permitindo 1 widget por disciplina na tela inicial.
 */
interface WidgetBindings {
    fun saveCourseKey(appWidgetId: Int, courseKey: String)
    fun getCourseKey(appWidgetId: Int): String?
    fun remove(appWidgetId: Int)
    fun clearAll()
}

/**
 * Persistência local apenas do vínculo appWidgetId -> courseKey (sem credenciais ou PII).
 */
class WidgetBindingsStore(context: Context) : WidgetBindings {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    override fun saveCourseKey(appWidgetId: Int, courseKey: String) {
        prefs.edit().putString(keyFor(appWidgetId), courseKey).apply()
    }

    override fun getCourseKey(appWidgetId: Int): String? =
        prefs.getString(keyFor(appWidgetId), null)?.takeIf { it.isNotBlank() }

    override fun remove(appWidgetId: Int) {
        prefs.edit().remove(keyFor(appWidgetId)).apply()
    }

    override fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun keyFor(appWidgetId: Int): String = "$KEY_PREFIX$appWidgetId"

    companion object {
        private const val PREFS_NAME = "sigaa_widget_bindings"
        private const val KEY_PREFIX = "course_widget_"
    }
}

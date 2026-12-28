package dev.facilita.sigaadebolso.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sigaa_app_preferences",
)

data class AppPreferencesState(
    val isDarkTheme: Boolean = true,
    val syncEnabled: Boolean = true,
    val syncIntervalHours: Int = 6,
    val notificationsEnabled: Boolean = true,
    val notifyNewGrade: Boolean = true,
    val notifyNewAbsence: Boolean = true,
    val notifyAbsenceLimit: Boolean = true,
    val notifyNewMaterial: Boolean = true,
    val campusScope: String = "fortaleza",
)

/**
 * Preferências não-sensíveis do app (tema, intervalo de sync, alertas e campus).
 * Credenciais NUNCA são salvas aqui — ficam isoladas em SecureCredentialVault.
 */
class AppPreferences(context: Context) {
    private val dataStore = context.applicationContext.appPreferencesDataStore

    val stateFlow: Flow<AppPreferencesState> = dataStore.data.map { prefs ->
        val rawInterval = prefs[KEY_SYNC_INTERVAL_HOURS] ?: 6
        AppPreferencesState(
            isDarkTheme = prefs[KEY_DARK_THEME] ?: true,
            syncEnabled = prefs[KEY_SYNC_ENABLED] ?: true,
            syncIntervalHours = rawInterval.coerceIn(6, 12),
            notificationsEnabled = prefs[KEY_NOTIF_ENABLED] ?: true,
            notifyNewGrade = prefs[KEY_NOTIFY_NEW_GRADE] ?: true,
            notifyNewAbsence = prefs[KEY_NOTIFY_NEW_ABSENCE] ?: true,
            notifyAbsenceLimit = prefs[KEY_NOTIFY_ABSENCE_LIMIT] ?: true,
            notifyNewMaterial = prefs[KEY_NOTIFY_NEW_MATERIAL] ?: true,
            campusScope = prefs[KEY_CAMPUS_SCOPE] ?: "fortaleza",
        )
    }

    suspend fun current(): AppPreferencesState = stateFlow.first()

    suspend fun setDarkTheme(isDark: Boolean) {
        dataStore.edit { it[KEY_DARK_THEME] = isDark }
    }

    suspend fun setSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SYNC_ENABLED] = enabled }
    }

    suspend fun setSyncIntervalHours(hours: Int) {
        val safe = hours.coerceIn(6, 12)
        dataStore.edit { it[KEY_SYNC_INTERVAL_HOURS] = safe }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIF_ENABLED] = enabled }
    }

    suspend fun setNotifyNewGrade(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFY_NEW_GRADE] = enabled }
    }

    suspend fun setNotifyNewAbsence(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFY_NEW_ABSENCE] = enabled }
    }

    suspend fun setNotifyAbsenceLimit(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFY_ABSENCE_LIMIT] = enabled }
    }

    suspend fun setNotifyNewMaterial(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFY_NEW_MATERIAL] = enabled }
    }

    suspend fun setCampusScope(scope: String) {
        dataStore.edit { it[KEY_CAMPUS_SCOPE] = scope.lowercase() }
    }

    suspend fun resetForLogout() {
        dataStore.edit { prefs ->
            val keepDarkTheme = prefs[KEY_DARK_THEME] ?: true
            prefs.clear()
            prefs[KEY_DARK_THEME] = keepDarkTheme
        }
    }

    companion object {
        private val KEY_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        private val KEY_SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
        private val KEY_SYNC_INTERVAL_HOURS = intPreferencesKey("sync_interval_hours")
        private val KEY_NOTIF_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val KEY_NOTIFY_NEW_GRADE = booleanPreferencesKey("notify_new_grade")
        private val KEY_NOTIFY_NEW_ABSENCE = booleanPreferencesKey("notify_new_absence")
        private val KEY_NOTIFY_ABSENCE_LIMIT = booleanPreferencesKey("notify_absence_limit")
        private val KEY_NOTIFY_NEW_MATERIAL = booleanPreferencesKey("notify_new_material")
        private val KEY_CAMPUS_SCOPE = stringPreferencesKey("campus_scope")

        val SUPPORTED_CAMPUSES = listOf(
            "fortaleza" to "Fortaleza",
            "sobral" to "Sobral",
            "quixada" to "Quixadá",
            "russas" to "Russas",
            "crateus" to "Crateús",
            "itapaje" to "Itapajé",
        )
    }
}

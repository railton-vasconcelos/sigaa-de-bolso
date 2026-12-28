package dev.facilita.sigaadebolso.data.repository

import dev.facilita.sigaadebolso.data.calendar.UfcCalendarRepository
import dev.facilita.sigaadebolso.data.local.AppPreferences
import dev.facilita.sigaadebolso.data.local.CourseSnapshotCodec
import dev.facilita.sigaadebolso.data.local.CredentialVault
import dev.facilita.sigaadebolso.data.local.LastCrashStore
import dev.facilita.sigaadebolso.data.local.SigaaCredentials
import dev.facilita.sigaadebolso.data.local.SigaaDao
import dev.facilita.sigaadebolso.data.local.SyncMetaEntity
import dev.facilita.sigaadebolso.data.sigaa.SigaaBond
import dev.facilita.sigaadebolso.data.sigaa.SigaaClient
import dev.facilita.sigaadebolso.data.sigaa.SigaaHtmlUtils
import dev.facilita.sigaadebolso.data.sigaa.SigaaLoginFlow
import dev.facilita.sigaadebolso.data.sigaa.SigaaLoginResult
import dev.facilita.sigaadebolso.data.sigaa.SigaaPortalData
import dev.facilita.sigaadebolso.data.sigaa.parsers.PortalParser
import dev.facilita.sigaadebolso.data.sync.CourseStorage
import dev.facilita.sigaadebolso.data.sync.SigaaSyncEngine
import dev.facilita.sigaadebolso.data.sync.SigaaSyncOutcome
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendarData
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.SyncMeta
import dev.facilita.sigaadebolso.sync.LocalNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.jsoup.Jsoup
import java.io.IOException

sealed interface SyncExecutionResult {
    data class Success(val outcome: SigaaSyncOutcome) : SyncExecutionResult
    data class BondRequired(val bonds: List<SigaaBond>) : SyncExecutionResult
    data class AuthRequired(val reason: String, val requiresWebView: Boolean = false) : SyncExecutionResult
    data object NoCredentials : SyncExecutionResult
    data class TransientError(val message: String) : SyncExecutionResult
    data class PermanentError(val message: String) : SyncExecutionResult
}

/**
 * Repositório único offline-first do SIGAA de Bolso.
 * Coordena login direto, seleção de vínculo, sync incremental no Room, notificações locais e limpeza segura.
 */
class SigaaRepository(
    private val dao: SigaaDao,
    private val credentialVault: CredentialVault,
    private val appPreferences: AppPreferences,
    private val sigaaClient: SigaaClient,
    private val sigaaLoginFlow: SigaaLoginFlow,
    private val calendarRepository: UfcCalendarRepository,
    private val notifier: LocalNotifier,
    private val onDataChanged: suspend () -> Unit = {},
    private val onLogoutCleared: suspend () -> Unit = {},
) {
    private val courseStorage = object : CourseStorage {
        override suspend fun readAll(): List<CourseSnapshot> =
            dao.getAllCourses().map(CourseSnapshotCodec::toSnapshot)

        override suspend fun replaceAll(
            courses: List<CourseSnapshot>,
            semester: String?,
            syncedAtMillis: Long,
        ) {
            dao.replaceAllCourses(courses.map(CourseSnapshotCodec::toEntity))
            dao.upsertSyncMeta(
                SyncMetaEntity(
                    semester = semester,
                    lastSyncedAtMillis = syncedAtMillis,
                    lastAttemptAtMillis = syncedAtMillis,
                    lastError = null,
                ),
            )
        }
    }

    val syncEngine = SigaaSyncEngine(
        client = sigaaClient,
        loginFlow = sigaaLoginFlow,
        storage = courseStorage,
    )

    val coursesFlow: Flow<List<CourseSnapshot>> = dao.observeCourses().map { list ->
        list.map(CourseSnapshotCodec::toSnapshot)
    }

    val syncMetaFlow: Flow<SyncMeta> = dao.observeSyncMeta().map(CourseSnapshotCodec::toSyncMeta)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _calendar = MutableStateFlow<UfcCalendarData?>(null)
    val calendar: StateFlow<UfcCalendarData?> = _calendar.asStateFlow()

    suspend fun loadInitialCalendar(): UfcCalendarData {
        val loaded = calendarRepository.loadBestAvailable()
        _calendar.value = loaded
        return loaded
    }

    suspend fun refreshPublicCalendar(): Result<UfcCalendarData> {
        val result = calendarRepository.refreshFromPublicStaticJson()
        result.onSuccess { _calendar.value = it }
        return result
    }

    suspend fun hasSavedSessionOrCache(): Boolean =
        credentialVault.hasCredentials() || dao.getAllCourses().isNotEmpty()

    suspend fun hasSavedCredentials(): Boolean = credentialVault.hasCredentials()

    suspend fun loginAndSync(
        username: String,
        password: String,
    ): SigaaLoginResult {
        _isSyncing.value = true
        return try {
            val result = sigaaLoginFlow.login(username = username, password = password)
            when (result) {
                is SigaaLoginResult.Success -> {
                    runCatching {
                        credentialVault.save(SigaaCredentials(username = username, password = password))
                    }
                    try {
                        runSyncAndNotify(result.portal)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Throwable) {
                        return SigaaLoginResult.Error(formatStageError("sync", ex), ex)
                    }
                    result
                }
                is SigaaLoginResult.BondSelectionRequired -> {
                    runCatching {
                        credentialVault.save(SigaaCredentials(username = username, password = password))
                    }
                    result
                }
                is SigaaLoginResult.InvalidCredentials,
                is SigaaLoginResult.WebViewFallbackRequired,
                is SigaaLoginResult.Error,
                -> result
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Throwable) {
            SigaaLoginResult.Error(formatStageError("login", ex), ex)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun selectBondAndSync(bond: SigaaBond): SigaaLoginResult {
        _isSyncing.value = true
        return try {
            val result = sigaaLoginFlow.selectBond(bond)
            if (result is SigaaLoginResult.Success) {
                runCatching {
                    credentialVault.updateSelectedBond(bond.index, bond.label)
                }
                try {
                    runSyncAndNotify(result.portal)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Throwable) {
                    return SigaaLoginResult.Error(formatStageError("sync", ex), ex)
                }
            }
            result
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Throwable) {
            SigaaLoginResult.Error(formatStageError("vinculo", ex), ex)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun completeWebViewLogin(
        cookies: Map<String, String>,
        currentUrl: String,
    ): SigaaLoginResult {
        _isSyncing.value = true
        return try {
            sigaaClient.clearSession()
            sigaaClient.importSessionCookies(cookies)
            val response = sigaaClient.get(currentUrl)
            val doc = Jsoup.parse(response.body, response.finalUrl)

            if (SigaaHtmlUtils.isLoginPage(doc, response.finalUrl)) {
                return SigaaLoginResult.InvalidCredentials("Sessão da WebView não foi autenticada.")
            }
            if (SigaaHtmlUtils.isBondSelectionPage(doc, response.finalUrl)) {
                val bonds = PortalParser.parseBonds(response.body)
                return if (bonds.isNotEmpty()) {
                    SigaaLoginResult.BondSelectionRequired(bonds = bonds, pageHtml = response.body)
                } else {
                    SigaaLoginResult.Error("Tela de vínculos encontrada, mas nenhum vínculo pôde ser lido.")
                }
            }

            val portal = PortalParser.parse(response.body)
            runSyncAndNotify(portal)
            SigaaLoginResult.Success(portal = portal, portalHtml = response.body)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Throwable) {
            SigaaLoginResult.Error(formatStageError("webview", ex), ex)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun syncWithSavedCredentials(): SyncExecutionResult {
        val credentials = credentialVault.read() ?: return SyncExecutionResult.NoCredentials
        _isSyncing.value = true
        val attemptAt = System.currentTimeMillis()
        return try {
            when (
                val loginResult = sigaaLoginFlow.login(
                    username = credentials.username,
                    password = credentials.password,
                    preferredBondIndex = credentials.selectedBondIndex,
                )
            ) {
                is SigaaLoginResult.Success -> {
                    val outcome = runSyncAndNotify(loginResult.portal)
                    SyncExecutionResult.Success(outcome)
                }
                is SigaaLoginResult.BondSelectionRequired -> {
                    recordSyncError(attemptAt, "Selecione o vínculo novamente no app.")
                    SyncExecutionResult.BondRequired(loginResult.bonds)
                }
                is SigaaLoginResult.InvalidCredentials -> {
                    recordSyncError(attemptAt, loginResult.message)
                    SyncExecutionResult.AuthRequired(loginResult.message, requiresWebView = false)
                }
                is SigaaLoginResult.WebViewFallbackRequired -> {
                    recordSyncError(attemptAt, loginResult.reason)
                    SyncExecutionResult.AuthRequired(loginResult.reason, requiresWebView = true)
                }
                is SigaaLoginResult.Error -> {
                    recordSyncError(attemptAt, loginResult.message)
                    if (loginResult.cause is IOException) {
                        SyncExecutionResult.TransientError(loginResult.message)
                    } else {
                        SyncExecutionResult.PermanentError(loginResult.message)
                    }
                }
            }
        } catch (ex: IOException) {
            val msg = SigaaLoginFlow.describeNetworkError(ex)
            recordSyncError(attemptAt, msg)
            SyncExecutionResult.TransientError(msg)
        } catch (ex: Exception) {
            val msg = ex.message ?: "Falha inesperada na sincronização."
            recordSyncError(attemptAt, msg)
            SyncExecutionResult.PermanentError(msg)
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun runSyncAndNotify(portal: SigaaPortalData): SigaaSyncOutcome {
        val outcome = syncEngine.syncFromPortal(portal)
        runCatching {
            val prefs = appPreferences.current()
            notifier.notifyChanges(outcome.changes, prefs)
        }
        runCatching { onDataChanged() }
        return outcome
    }

    private fun formatStageError(stage: String, ex: Throwable): String =
        "Falha na etapa [$stage]: ${LastCrashStore.formatCrashSummary(ex)}"

    private suspend fun recordSyncError(attemptAtMillis: Long, message: String) {
        val existing = dao.getSyncMeta()
        dao.upsertSyncMeta(
            SyncMetaEntity(
                semester = existing?.semester,
                lastSyncedAtMillis = existing?.lastSyncedAtMillis,
                lastAttemptAtMillis = attemptAtMillis,
                lastError = message,
            ),
        )
    }

    suspend fun logoutAndClearAll() {
        sigaaClient.clearSession()
        credentialVault.clear()
        dao.clearCourses()
        dao.clearSyncMeta()
        dao.clearCalendarCache()
        appPreferences.resetForLogout()
        runCatching { onLogoutCleared() }
    }
}

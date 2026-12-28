package dev.facilita.sigaadebolso.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import dev.facilita.sigaadebolso.data.local.AppPreferencesState
import dev.facilita.sigaadebolso.data.local.LastCrashStore
import dev.facilita.sigaadebolso.data.repository.SyncExecutionResult
import dev.facilita.sigaadebolso.data.sigaa.SigaaLoginResult
import dev.facilita.sigaadebolso.di.AppContainer
import dev.facilita.sigaadebolso.domain.calendar.IcsExporter
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendar
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.SyncMeta
import dev.facilita.sigaadebolso.sync.SyncScheduler
import dev.facilita.sigaadebolso.ui.components.SigaaWebViewDialog
import dev.facilita.sigaadebolso.ui.screens.CourseDetailScreen
import dev.facilita.sigaadebolso.ui.screens.HomeScreen
import dev.facilita.sigaadebolso.ui.screens.LoginScreen
import dev.facilita.sigaadebolso.ui.screens.LoginUiState
import dev.facilita.sigaadebolso.ui.screens.SettingsScreen
import dev.facilita.sigaadebolso.ui.screens.TimetableScreen
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens
import dev.facilita.sigaadebolso.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

@Composable
fun SigaaDeBolsoApp(
    container: AppContainer,
    initialCourseKey: String?,
    onConsumedInitialCourseKey: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = InstrumentoThemeTokens.colors

    val prefs by container.appPreferences.stateFlow.collectAsState(initial = AppPreferencesState())
    val courses by container.repository.coursesFlow.collectAsState(initial = emptyList())
    val syncMeta by container.repository.syncMetaFlow.collectAsState(
        initial = SyncMeta(semester = null, lastSyncedAtMillis = null, lastAttemptAtMillis = null, lastError = null),
    )
    val isSyncing by container.repository.isSyncing.collectAsState()
    val calendarData by container.repository.calendar.collectAsState()

    var bootstrapped by remember { mutableStateOf(false) }
    var hasOfflineCache by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf<AppScreen>(AppScreen.Login) }
    var loginState by remember { mutableStateOf(LoginUiState()) }
    var syncFeedback by remember { mutableStateOf<String?>(null) }
    var calendarFeedback by remember { mutableStateOf<String?>(null) }
    var showWebViewUrl by remember { mutableStateOf<String?>(null) }
    var pendingIcsContent by remember { mutableStateOf<String?>(null) }
    var lastCrashSummary by remember { mutableStateOf(LastCrashStore.read(context)) }
    var hasNotifPermission by remember {
        mutableStateOf(container.localNotifier.hasNotificationPermission())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted
    }

    val createIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar"),
    ) { uri ->
        val content = pendingIcsContent
        pendingIcsContent = null
        if (uri != null && !content.isNullOrEmpty()) {
            scope.launch(Dispatchers.IO) {
                val message = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(content.toByteArray(Charsets.UTF_8))
                    }
                }.fold(
                    onSuccess = { "Grade .ics salva com sucesso." },
                    onFailure = { "Falha ao gravar arquivo .ics." },
                )
                withContext(Dispatchers.Main) {
                    syncFeedback = message
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        container.localNotifier.ensureChannels()
        container.repository.loadInitialCalendar()
        val loadedPrefs = container.appPreferences.current()
        val hasCreds = container.repository.hasSavedCredentials()
        val hasSession = container.repository.hasSavedSessionOrCache()
        hasOfflineCache = hasSession
        screen = if (hasSession) AppScreen.Main(MainTab.HOME) else AppScreen.Login
        if (hasCreds && loadedPrefs.syncEnabled) {
            SyncScheduler.schedulePeriodic(context, loadedPrefs.syncIntervalHours)
        }
        bootstrapped = true
    }

    LaunchedEffect(initialCourseKey, bootstrapped) {
        if (bootstrapped && !initialCourseKey.isNullOrBlank()) {
            screen = AppScreen.CourseDetail(courseKey = initialCourseKey, returnTab = MainTab.HOME)
            onConsumedInitialCourseKey()
        }
    }

    val activeSemester = remember(calendarData, syncMeta.semester) {
        calendarData?.let { UfcCalendar.findSemester(it, syncMeta.semester) }
    }

    fun buildIcsOrNull(): String? {
        val semester = activeSemester ?: return null
        val start = runCatching { LocalDate.parse(semester.startDate) }.getOrNull() ?: return null
        val end = runCatching { LocalDate.parse(semester.endDate) }.getOrNull() ?: return null
        val excluded = UfcCalendar.excludedDatesSet(
            semester = semester,
            allowedScopes = setOf("nacional", "ceara", "ufc", prefs.campusScope),
        )
        return IcsExporter.buildIcs(
            courses = courses,
            semesterId = semester.id,
            semesterStartDate = start,
            semesterEndDate = end,
            excludedDates = excluded,
        )
    }

    fun shareIcsFile() {
        val content = buildIcsOrNull() ?: return
        val semId = activeSemester?.id ?: "ufc"
        scope.launch(Dispatchers.IO) {
            runCatching {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val file = File(exportDir, "ufc-$semId.ics")
                file.writeText(content, Charsets.UTF_8)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/calendar"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Grade UFC $semId")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(Intent.createChooser(shareIntent, "Compartilhar grade .ics"))
                }
            }.onFailure {
                withContext(Dispatchers.Main) {
                    syncFeedback = "Não foi possível compartilhar o arquivo .ics."
                }
            }
        }
    }

    fun handleLoginResult(result: SigaaLoginResult) {
        when (result) {
            is SigaaLoginResult.Success -> {
                loginState = LoginUiState()
                hasOfflineCache = true
                syncFeedback = "Turmas atualizadas (${result.portal.courses.size})."
                screen = AppScreen.Main(MainTab.HOME)
                if (prefs.syncEnabled) {
                    runCatching { SyncScheduler.schedulePeriodic(context, prefs.syncIntervalHours) }
                }
            }
            is SigaaLoginResult.BondSelectionRequired -> {
                loginState = LoginUiState(pendingBonds = result.bonds)
            }
            is SigaaLoginResult.InvalidCredentials -> {
                loginState = LoginUiState(errorMessage = result.message)
            }
            is SigaaLoginResult.WebViewFallbackRequired -> {
                loginState = LoginUiState(
                    webViewSuggestedReason = result.reason,
                    webViewTargetUrl = result.targetUrl,
                )
            }
            is SigaaLoginResult.Error -> {
                loginState = LoginUiState(errorMessage = result.message)
            }
        }
    }

    fun runManualSync() {
        if (isSyncing) return
        scope.launch {
            syncFeedback = null
            when (val result = container.repository.syncWithSavedCredentials()) {
                is SyncExecutionResult.Success -> {
                    val count = result.outcome.courses.size
                    val partial = result.outcome.partialFailures
                    syncFeedback = if (partial > 0) {
                        "Sync concluído ($count turma(s), $partial aba(s) mantida(s) em cache)."
                    } else {
                        "Sincronizado ($count turma(s))."
                    }
                }
                is SyncExecutionResult.BondRequired -> {
                    loginState = LoginUiState(pendingBonds = result.bonds)
                    screen = AppScreen.Login
                }
                is SyncExecutionResult.AuthRequired -> {
                    if (result.requiresWebView) {
                        loginState = LoginUiState(webViewSuggestedReason = result.reason)
                    } else {
                        loginState = LoginUiState(errorMessage = result.reason)
                    }
                    syncFeedback = result.reason
                }
                SyncExecutionResult.NoCredentials -> {
                    screen = AppScreen.Login
                }
                is SyncExecutionResult.TransientError -> {
                    syncFeedback = result.message
                }
                is SyncExecutionResult.PermanentError -> {
                    syncFeedback = result.message
                }
            }
        }
    }

    if (!bootstrapped) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = colors.accent)
        }
        return
    }

    val currentScreen = screen
    if (currentScreen is AppScreen.CourseDetail) {
        BackHandler {
            screen = AppScreen.Main(currentScreen.returnTab)
        }
    }

    Crossfade(targetState = currentScreen, label = "AppScreenCrossfade") { target ->
        when (target) {
            AppScreen.Login -> {
                LoginScreen(
                    state = loginState,
                    hasOfflineCache = hasOfflineCache,
                    lastCrashSummary = lastCrashSummary,
                    onDismissLastCrash = {
                        LastCrashStore.clear(context)
                        lastCrashSummary = null
                    },
                    onLoginSubmit = { user, pass ->
                        loginState = loginState.copy(isLoading = true, errorMessage = null, webViewSuggestedReason = null)
                        scope.launch {
                            try {
                                val result = container.repository.loginAndSync(user, pass)
                                handleLoginResult(result)
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Throwable) {
                                loginState = LoginUiState(
                                    errorMessage = "Falha inesperada (${ex.javaClass.simpleName}): ${ex.message?.take(140) ?: "sem detalhes"}",
                                )
                            }
                        }
                    },
                    onSelectBond = { bond ->
                        loginState = loginState.copy(isLoading = true, errorMessage = null)
                        scope.launch {
                            try {
                                val result = container.repository.selectBondAndSync(bond)
                                handleLoginResult(result)
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Throwable) {
                                loginState = LoginUiState(
                                    errorMessage = "Falha inesperada (${ex.javaClass.simpleName}): ${ex.message?.take(140) ?: "sem detalhes"}",
                                )
                            }
                        }
                    },
                    onCancelBondSelection = {
                        loginState = LoginUiState()
                    },
                    onOpenWebView = { targetUrl ->
                        showWebViewUrl = targetUrl ?: "${container.sigaaConfig.baseUrl.trimEnd('/')}/verTelaLogin.do"
                    },
                    onContinueOffline = {
                        screen = AppScreen.Main(MainTab.HOME)
                    },
                )
            }

            is AppScreen.Main -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (target.tab) {
                            MainTab.HOME -> HomeScreen(
                                courses = courses,
                                syncMeta = syncMeta,
                                activeSemester = activeSemester,
                                campusScope = prefs.campusScope,
                                isSyncing = isSyncing,
                                syncFeedback = syncFeedback,
                                onRefreshClick = { runManualSync() },
                                onOpenCourse = { key ->
                                    screen = AppScreen.CourseDetail(key, returnTab = MainTab.HOME)
                                },
                                onOpenLogin = { screen = AppScreen.Login },
                            )

                            MainTab.TIMETABLE -> TimetableScreen(
                                courses = courses,
                                activeSemester = activeSemester,
                                campusScope = prefs.campusScope,
                                onExportIcsSave = {
                                    val ics = buildIcsOrNull()
                                    if (ics != null) {
                                        pendingIcsContent = ics
                                        val semId = activeSemester?.id ?: "ufc"
                                        createIcsLauncher.launch("ufc-$semId.ics")
                                    }
                                },
                                onExportIcsShare = { shareIcsFile() },
                                onOpenCourse = { key ->
                                    screen = AppScreen.CourseDetail(key, returnTab = MainTab.TIMETABLE)
                                },
                            )

                            MainTab.SETTINGS -> SettingsScreen(
                                prefs = prefs,
                                syncMeta = syncMeta,
                                isSyncing = isSyncing,
                                hasNotificationPermission = hasNotifPermission,
                                calendarFeedback = calendarFeedback,
                                onToggleTheme = { isDark ->
                                    scope.launch {
                                        container.appPreferences.setDarkTheme(isDark)
                                        WidgetUpdater.refreshAll(context)
                                    }
                                },
                                onToggleSyncEnabled = { enabled ->
                                    scope.launch {
                                        container.appPreferences.setSyncEnabled(enabled)
                                        if (enabled) {
                                            SyncScheduler.schedulePeriodic(context, prefs.syncIntervalHours)
                                        } else {
                                            SyncScheduler.cancel(context)
                                        }
                                    }
                                },
                                onChangeSyncInterval = { hours ->
                                    scope.launch {
                                        container.appPreferences.setSyncIntervalHours(hours)
                                        if (prefs.syncEnabled) {
                                            SyncScheduler.schedulePeriodic(context, hours)
                                        }
                                    }
                                },
                                onManualSync = { runManualSync() },
                                onToggleNotifications = { enabled ->
                                    scope.launch {
                                        container.appPreferences.setNotificationsEnabled(enabled)
                                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                },
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onToggleNotifyNewGrade = { enabled ->
                                    scope.launch { container.appPreferences.setNotifyNewGrade(enabled) }
                                },
                                onToggleNotifyNewAbsence = { enabled ->
                                    scope.launch { container.appPreferences.setNotifyNewAbsence(enabled) }
                                },
                                onToggleNotifyAbsenceLimit = { enabled ->
                                    scope.launch { container.appPreferences.setNotifyAbsenceLimit(enabled) }
                                },
                                onToggleNotifyNewMaterial = { enabled ->
                                    scope.launch { container.appPreferences.setNotifyNewMaterial(enabled) }
                                },
                                onChangeCampus = { campus ->
                                    scope.launch {
                                        container.appPreferences.setCampusScope(campus)
                                        WidgetUpdater.refreshAll(context)
                                    }
                                },
                                onRefreshCalendar = {
                                    calendarFeedback = "Consultando facilita.dev/agenda/calendario-ufc.json..."
                                    scope.launch {
                                        val res = container.repository.refreshPublicCalendar()
                                        res.onSuccess { WidgetUpdater.refreshAll(context) }
                                        calendarFeedback = res.fold(
                                            onSuccess = { "Calendário atualizado (${it.semesters.size} semestres)." },
                                            onFailure = { "Falha ao atualizar: ${it.message ?: "sem conexão"}" },
                                        )
                                    }
                                },
                                onLogoutConfirmed = {
                                    scope.launch {
                                        SyncScheduler.cancel(context)
                                        container.repository.logoutAndClearAll()
                                        hasOfflineCache = false
                                        syncFeedback = null
                                        loginState = LoginUiState()
                                        screen = AppScreen.Login
                                    }
                                },
                            )
                        }
                    }
                    InstrumentoBottomNav(
                        activeTab = target.tab,
                        onSelectTab = { newTab ->
                            screen = AppScreen.Main(newTab)
                        },
                    )
                }
            }

            is AppScreen.CourseDetail -> {
                val course: CourseSnapshot? = courses.firstOrNull { it.courseKey == target.courseKey }
                if (course == null) {
                    LaunchedEffect(target.courseKey) {
                        screen = AppScreen.Main(target.returnTab)
                    }
                } else {
                    CourseDetailScreen(
                        course = course,
                        onBack = { screen = AppScreen.Main(target.returnTab) },
                    )
                }
            }
        }
    }

    val webViewUrl = showWebViewUrl
    if (webViewUrl != null) {
        SigaaWebViewDialog(
            initialUrl = webViewUrl,
            allowedBaseUrl = container.sigaaConfig.baseUrl,
            onAuthenticated = { cookies, url ->
                showWebViewUrl = null
                loginState = loginState.copy(isLoading = true, errorMessage = null, webViewSuggestedReason = null)
                scope.launch {
                    try {
                        val result = container.repository.completeWebViewLogin(cookies, url)
                        handleLoginResult(result)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Throwable) {
                        loginState = LoginUiState(
                            errorMessage = "Falha inesperada (${ex.javaClass.simpleName}): ${ex.message?.take(140) ?: "sem detalhes"}",
                        )
                    }
                }
            },
            onDismiss = {
                showWebViewUrl = null
            },
        )
    }
}

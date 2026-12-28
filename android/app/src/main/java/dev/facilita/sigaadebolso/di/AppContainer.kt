package dev.facilita.sigaadebolso.di

import android.content.Context
import dev.facilita.sigaadebolso.data.calendar.UfcCalendarRepository
import dev.facilita.sigaadebolso.data.local.AppPreferences
import dev.facilita.sigaadebolso.data.local.CredentialVault
import dev.facilita.sigaadebolso.data.local.SecureCredentialVault
import dev.facilita.sigaadebolso.data.local.SigaaDatabase
import dev.facilita.sigaadebolso.data.repository.SigaaRepository
import dev.facilita.sigaadebolso.data.sigaa.SigaaClient
import dev.facilita.sigaadebolso.data.sigaa.SigaaConfig
import dev.facilita.sigaadebolso.data.sigaa.SigaaLoginFlow
import dev.facilita.sigaadebolso.sync.LocalNotifier
import dev.facilita.sigaadebolso.widget.WidgetBindingsStore
import dev.facilita.sigaadebolso.widget.WidgetUpdater

/**
 * Contêiner de injeção manual de dependências (sem Hilt/Dagger).
 * Inicialização preguiçosa evita I/O de Keystore/Room/OkHttp na main thread durante o onCreate.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val credentialVault: CredentialVault by lazy {
        SecureCredentialVault.create(appContext)
    }

    val appPreferences: AppPreferences by lazy {
        AppPreferences(appContext)
    }

    val database: SigaaDatabase by lazy {
        SigaaDatabase.getInstance(appContext)
    }

    val sigaaConfig: SigaaConfig = SigaaConfig()

    val sigaaClient: SigaaClient by lazy {
        SigaaClient(config = sigaaConfig)
    }

    val sigaaLoginFlow: SigaaLoginFlow by lazy {
        SigaaLoginFlow(client = sigaaClient)
    }

    val calendarRepository: UfcCalendarRepository by lazy {
        UfcCalendarRepository(
            context = appContext,
            dao = database.sigaaDao(),
        )
    }

    val localNotifier: LocalNotifier by lazy {
        LocalNotifier(appContext)
    }

    val repository: SigaaRepository by lazy {
        SigaaRepository(
            dao = database.sigaaDao(),
            credentialVault = credentialVault,
            appPreferences = appPreferences,
            sigaaClient = sigaaClient,
            sigaaLoginFlow = sigaaLoginFlow,
            calendarRepository = calendarRepository,
            notifier = localNotifier,
            onDataChanged = { WidgetUpdater.refreshAll(appContext) },
            onLogoutCleared = {
                WidgetBindingsStore(appContext).clearAll()
                WidgetUpdater.refreshAll(appContext)
            },
        )
    }
}

/**
 * Singleton de processo para garantir instância única de DataStore/Room/SigaaClient
 * entre MainActivity e SigaaSyncWorker.
 */
object AppContainerHolder {
    @Volatile
    private var instance: AppContainer? = null

    fun get(context: Context): AppContainer =
        instance ?: synchronized(this) {
            instance ?: AppContainer(context.applicationContext).also { instance = it }
        }
}

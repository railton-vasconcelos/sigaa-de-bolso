package dev.facilita.sigaadebolso.di

import android.content.Context
import dev.facilita.sigaadebolso.data.local.CredentialVault
import dev.facilita.sigaadebolso.data.local.SecureCredentialVault
import dev.facilita.sigaadebolso.data.sigaa.SigaaClient
import dev.facilita.sigaadebolso.data.sigaa.SigaaConfig
import dev.facilita.sigaadebolso.data.sigaa.SigaaLoginFlow

/**
 * Contêiner de injeção manual de dependências (sem Hilt/Dagger).
 * Inicialização preguiçosa evita I/O de Keystore/OkHttp na main thread durante o onCreate.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val credentialVault: CredentialVault by lazy {
        SecureCredentialVault.create(appContext)
    }

    val sigaaConfig: SigaaConfig = SigaaConfig()

    val sigaaClient: SigaaClient by lazy {
        SigaaClient(config = sigaaConfig)
    }

    val sigaaLoginFlow: SigaaLoginFlow by lazy {
        SigaaLoginFlow(client = sigaaClient)
    }
}

package dev.facilita.sigaadebolso.di

import android.content.Context

/**
 * Contêiner de injeção manual de dependências (sem Hilt/Dagger).
 * Será expandido no Marco 4 com Room, DataStore + Tink e SigaaClient (OkHttp).
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
}

package dev.facilita.sigaadebolso.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.facilita.sigaadebolso.data.repository.SyncExecutionResult
import dev.facilita.sigaadebolso.di.AppContainerHolder

/**
 * Worker periódico (6–12h) para sincronizar o SIGAA diretamente do aparelho,
 * detectar mudanças no snapshot local e disparar alertas locais sem servidor próprio.
 */
class SigaaSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = AppContainerHolder.get(applicationContext)
        val prefs = container.appPreferences.current()
        if (!prefs.syncEnabled) {
            return Result.success()
        }

        return when (container.repository.syncWithSavedCredentials()) {
            is SyncExecutionResult.Success -> Result.success()
            is SyncExecutionResult.TransientError -> Result.retry()
            is SyncExecutionResult.AuthRequired,
            is SyncExecutionResult.NoCredentials,
            is SyncExecutionResult.BondRequired,
            is SyncExecutionResult.PermanentError,
            -> Result.failure()
        }
    }
}

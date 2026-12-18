package ru.procoins.reborn.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ru.procoins.reborn.ProCoinsApp
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.repository.AutoSyncScheduler
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as ProCoinsApp).container
        if (container.sessionRepository.currentSession() == null) return Result.success()
        return when (val result = container.syncRepository.sync()) {
            is ApiResult.Ok -> Result.success()
            is ApiResult.Failure -> when (result.error) {
                AppError.SessionExpired -> Result.success()
                AppError.Network -> if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
                else -> Result.failure()
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}

/** WorkManager-реализация планировщика: ViewModel не знает про Context. */
class WorkManagerAutoSyncScheduler(private val context: Context) : AutoSyncScheduler {

    override fun setEnabled(enabled: Boolean) {
        if (enabled) enable() else disable()
    }

    private fun enable() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(SYNC_PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    private fun disable() {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
    }

    private companion object {
        const val PERIODIC_WORK = "procoins-periodic-sync"
        const val SYNC_PERIOD_HOURS = 6L
    }
}

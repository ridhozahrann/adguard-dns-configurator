package dev.ridho.agdnsc.core.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.ridho.agdnsc.App

class QuotaWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? App ?: return Result.success()
        val container = app.container
        if (!container.prefs.quotaAlertsEnabled) return Result.success()

        container.sessionRepository.bootstrap()
        val data = container.sessionRepository.state.value.data ?: return Result.success()
        if (data.offline) return Result.retry()

        QuotaAlerts.notifyIfNeeded(applicationContext, data.limits.requests)
        return Result.success()
    }
}

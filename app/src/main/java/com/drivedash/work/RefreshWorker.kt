package com.drivedash.work

import android.content.Context
import androidx.work.*
import androidx.glance.appwidget.updateAll
import com.drivedash.data.RefreshEngine
import com.drivedash.data.Prefs
import com.drivedash.widget.DriveDashWidget
import java.util.concurrent.TimeUnit

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val result = try {
            RefreshEngine(applicationContext).refresh(force = inputData.getBoolean(Scheduler.INPUT_FORCE, false))
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            clearRefreshIndicator()
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
        clearRefreshIndicator()
        return result
    }

    private suspend fun clearRefreshIndicator() {
        Prefs(applicationContext).update { it.copy(widgetRefreshing = false) }
        DriveDashWidget().updateAll(applicationContext)
    }
}

object Scheduler {
    const val INPUT_FORCE = "force_refresh"
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** WorkManager's minimum periodic interval is 15 min; Doze/battery saver may delay it further. */
    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES)
            .setConstraints(net)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("drivedash_periodic", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun refreshNow(ctx: Context, force: Boolean = false) {
        val req = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setInputData(workDataOf(INPUT_FORCE to force))
            .setConstraints(net).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("drivedash_now", ExistingWorkPolicy.REPLACE, req)
    }
}

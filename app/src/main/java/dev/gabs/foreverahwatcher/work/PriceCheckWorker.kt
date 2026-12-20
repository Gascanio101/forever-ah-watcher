package dev.gabs.foreverahwatcher.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.gabs.foreverahwatcher.ForeverAhApp
import kotlinx.coroutines.CancellationException

class PriceCheckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ForeverAhApp
        return try {
            val run = app.container.checker.checkEnabled()
            if (run.attempted > 0 && run.retryableFailures == run.attempted) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

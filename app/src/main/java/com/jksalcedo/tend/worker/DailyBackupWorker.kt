package com.jksalcedo.tend.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jksalcedo.tend.data.backup.DailyBackupManager
import kotlinx.coroutines.CancellationException
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class DailyBackupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {
    private val manager: DailyBackupManager by inject()

    override suspend fun doWork(): Result {
        return try {
            manager.runDailyBackup()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DailyBackupWorker", "Automatic backup did not complete", e)
            if (e is SecurityException || runAttemptCount >= 2) Result.failure() else Result.retry()
        }
    }
}

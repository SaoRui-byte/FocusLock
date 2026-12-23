package com.tyler.selfcontrol.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tyler.selfcontrol.domain.ExpiryScheduler
import com.tyler.selfcontrol.domain.LockManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager 兜底解锁任务：闹钟被系统拦截时仍能在稍后完成解锁。
 */
@HiltWorker
class UnlockWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val lockManager: LockManager,
    private val expiryScheduler: ExpiryScheduler
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            lockManager.reapplyActiveLocks()
            expiryScheduler.rescheduleAfterWorkerRun()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

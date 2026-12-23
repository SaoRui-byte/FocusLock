package com.tyler.selfcontrol.domain

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.tyler.selfcontrol.receiver.ExpiryAlarmReceiver
import com.tyler.selfcontrol.worker.UnlockWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 负责在最近一次解锁时间点唤醒：AlarmManager 为主，WorkManager 单次任务兜底。
 * 使用 ELAPSED_REALTIME_WAKEUP 基于单调时钟计时，不受修改系统时间影响。
 */
@Singleton
class ExpiryScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lockManager: LockManager
) {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private val alarmPendingIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, ExpiryAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 锁定列表变化、开机、时间变化后重新安排下一次到期唤醒。 */
    suspend fun reschedule() = withContext(Dispatchers.IO) {
        alarmManager.cancel(alarmPendingIntent)
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        scheduleNext(ExistingWorkPolicy.REPLACE)
    }

    /** 供 UnlockWorker 在自身执行期间安排下一次唤醒，避免取消自己。 */
    suspend fun rescheduleAfterWorkerRun() = withContext(Dispatchers.IO) {
        alarmManager.cancel(alarmPendingIntent)
        scheduleNext(ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    private suspend fun scheduleNext(workPolicy: ExistingWorkPolicy) {
        val nextExpiry = lockManager.getNextExpiry() ?: return
        val trustedNow = lockManager.trustedNow()
        val delayMillis = (nextExpiry - trustedNow).coerceAtLeast(0L)

        scheduleAlarm(delayMillis)

        val workRequest: OneTimeWorkRequest = OneTimeWorkRequestBuilder<UnlockWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            workPolicy,
            workRequest
        )
    }

    private fun scheduleAlarm(delayMillis: Long) {
        val triggerElapsed = SystemClock.elapsedRealtime() + delayMillis
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerElapsed,
                    alarmPendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerElapsed,
                    alarmPendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerElapsed,
                alarmPendingIntent
            )
        }
    }

    private companion object {
        const val REQUEST_CODE = 1001
        const val WORK_NAME = "focuslock_unlock_fallback"
    }
}

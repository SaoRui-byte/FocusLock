package com.tyler.selfcontrol.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tyler.selfcontrol.MainActivity
import com.tyler.selfcontrol.R
import com.tyler.selfcontrol.data.model.LockedApp
import com.tyler.selfcontrol.domain.ExpiryScheduler
import com.tyler.selfcontrol.domain.LockGuardState
import com.tyler.selfcontrol.domain.LockManager
import com.tyler.selfcontrol.domain.LockTime
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 锁定期内存活的前台守护服务：
 * - 动态监听装包广播，确保完整卸载后重装的应用被立即重新挂起；
 * - 显示常驻静默通知，不提供任何解锁入口；
 * - 所有锁到期后由 LockManager 停止本服务，不常驻、不轮询。
 */
@AndroidEntryPoint
class LockGuardService : Service() {

    @Inject
    lateinit var lockManager: LockManager

    @Inject
    lateinit var expiryScheduler: ExpiryScheduler

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var receiverRegistered = false

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            val packageName = intent.data?.schemeSpecificPart ?: return
            if (packageName == context.packageName) return
            if (action != Intent.ACTION_PACKAGE_ADDED && action != Intent.ACTION_PACKAGE_REPLACED) {
                return
            }

            serviceScope.launch {
                try {
                    lockManager.onPackageInstalled(packageName)
                    expiryScheduler.reschedule()
                } catch (e: SecurityException) {
                    Log.w(TAG, "Failed to handle package change for $packageName", e)
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Failed to handle package change for $packageName", e)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerPackageReceiver()

        // 锁定列表变化时刷新通知内容
        serviceScope.launch {
            lockManager.observeLocks().collect { locks ->
                val now = lockManager.trustedNow()
                val active = locks.filter { it.unlockAt > now }
                if (active.isNotEmpty()) {
                    updateNotification(active)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification(null))
        // 进程重建或服务被系统重启后补挂起一次，确保没有漏网的应用
        serviceScope.launch {
            try {
                lockManager.reapplyActiveLocks()
                expiryScheduler.reschedule()
            } catch (e: SecurityException) {
                Log.w(TAG, "Failed to reapply locks on guard start", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Failed to reapply locks on guard start", e)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(packageReceiver)
            receiverRegistered = false
        }
        serviceScope.cancel()
        LockGuardState.active = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerPackageReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        // 仅接收系统受保护的装包广播
        ContextCompat.registerReceiver(
            this,
            packageReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "锁定守护",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "锁定期内保持 FocusLock 运行，拦截应用重装绕过"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification(active: List<LockedApp>) {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(active))
    }

    private fun buildNotification(active: List<LockedApp>?): android.app.Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (active != null && active.isNotEmpty()) {
            val nextUnlock = active.minOf { it.unlockAt }
            "已锁定 ${active.size} 个应用 · 最早解锁 ${LockTime.formatDateTime(nextUnlock)}"
        } else {
            "正在守护已锁定的应用"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_lock)
            .setContentTitle("FocusLock 正在守护")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(contentIntent)
            .build()
    }

    private companion object {
        const val TAG = "LockGuardService"
        const val CHANNEL_ID = "focuslock_guard"
        const val NOTIFICATION_ID = 2001
    }
}

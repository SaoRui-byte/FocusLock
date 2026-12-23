package com.tyler.selfcontrol.domain

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.tyler.selfcontrol.service.LockGuardService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 通过前台服务实现锁定期守护；只在锁定期间运行。
 */
@Singleton
class AndroidLockGuard @Inject constructor(
    @ApplicationContext private val context: Context
) : LockGuard {

    override fun setActive(active: Boolean) {
        if (LockGuardState.active == active) return
        LockGuardState.active = active

        val intent = Intent(context, LockGuardService::class.java)
        try {
            if (active) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        } catch (e: IllegalStateException) {
            // 后台启动前台服务受限时失败不影响系统挂起本身，下次锁定状态同步再重试
            LockGuardState.active = false
            Log.w(TAG, "Unable to update lock guard service", e)
        } catch (e: SecurityException) {
            LockGuardState.active = false
            Log.w(TAG, "Unable to update lock guard service", e)
        }
    }

    private companion object {
        const val TAG = "AndroidLockGuard"
    }
}

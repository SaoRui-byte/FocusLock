package com.tyler.selfcontrol.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tyler.selfcontrol.domain.ExpiryScheduler
import com.tyler.selfcontrol.domain.LockManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 系统时间/时区变化时重新校核锁定状态。
 * 防改时间逻辑由 TimeGuard 保证，不会因时间跳变提前解锁。
 */
@AndroidEntryPoint
class TimeChangeReceiver : BroadcastReceiver() {

    @Inject
    lateinit var lockManager: LockManager

    @Inject
    lateinit var expiryScheduler: ExpiryScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_TIME_CHANGED && action != Intent.ACTION_TIMEZONE_CHANGED) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                lockManager.reapplyActiveLocks()
                expiryScheduler.reschedule()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

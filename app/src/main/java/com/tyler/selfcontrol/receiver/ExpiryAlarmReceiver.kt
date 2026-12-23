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
 * 到达解锁时间后执行解锁，并安排下一个到期闹钟。
 */
@AndroidEntryPoint
class ExpiryAlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var lockManager: LockManager

    @Inject
    lateinit var expiryScheduler: ExpiryScheduler

    override fun onReceive(context: Context, intent: Intent) {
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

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
 * 开机后重新应用锁定并恢复到期闹钟。
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var lockManager: LockManager

    @Inject
    lateinit var expiryScheduler: ExpiryScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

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

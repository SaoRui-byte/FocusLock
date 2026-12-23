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
 * 监听目标应用重装/更新，立即重新挂起；与前台服务无关，纯事件驱动。
 */
@AndroidEntryPoint
class PackageChangeReceiver : BroadcastReceiver() {

    @Inject
    lateinit var lockManager: LockManager

    @Inject
    lateinit var expiryScheduler: ExpiryScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val packageName = intent.data?.schemeSpecificPart
        val isSelfReplaced = action == Intent.ACTION_MY_PACKAGE_REPLACED

        val isTargetChange = packageName != null &&
            packageName != context.packageName &&
            (action == Intent.ACTION_PACKAGE_ADDED || action == Intent.ACTION_PACKAGE_REPLACED)
        if (!isSelfReplaced && !isTargetChange) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (isSelfReplaced) {
                    // FocusLock 自身更新后立即恢复全部锁定
                    lockManager.reapplyActiveLocks()
                } else if (packageName != null) {
                    lockManager.onPackageInstalled(packageName)
                }
                expiryScheduler.reschedule()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

package com.tyler.selfcontrol.domain

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 使用 SharedPreferences 保存时间锚点，并读取开机次数与单调时钟。
 */
@Singleton
class TimeGuard @Inject constructor(
    @ApplicationContext private val context: Context
) : TrustedTimeProvider {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun trustedNow(wallNow: Long): Long {
        val current = readAnchor()
        val bootCount = Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.BOOT_COUNT,
            -1
        )
        val elapsedNow = SystemClock.elapsedRealtime()

        val result = TimeAnchorPolicy.evaluate(current, wallNow, elapsedNow, bootCount)
        if (result.anchor != current) {
            writeAnchor(result.anchor)
        }
        return result.nowMs
    }

    @Synchronized
    override fun reset() {
        prefs.edit().clear().apply()
    }

    private fun readAnchor(): TimeAnchor? {
        if (!prefs.contains(KEY_WALL)) return null
        return TimeAnchor(
            wallMs = prefs.getLong(KEY_WALL, 0L),
            elapsedMs = prefs.getLong(KEY_ELAPSED, 0L),
            bootCount = prefs.getInt(KEY_BOOT, -1)
        )
    }

    private fun writeAnchor(anchor: TimeAnchor) {
        prefs.edit()
            .putLong(KEY_WALL, anchor.wallMs)
            .putLong(KEY_ELAPSED, anchor.elapsedMs)
            .putInt(KEY_BOOT, anchor.bootCount)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "focuslock_time_guard"
        const val KEY_WALL = "anchor_wall"
        const val KEY_ELAPSED = "anchor_elapsed"
        const val KEY_BOOT = "anchor_boot"
    }
}

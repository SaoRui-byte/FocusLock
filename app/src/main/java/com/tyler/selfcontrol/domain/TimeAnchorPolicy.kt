package com.tyler.selfcontrol.domain

import kotlin.math.abs

/**
 * 记录系统时间锚点：真实时间 = 墙钟时间 + 单调时钟。
 */
data class TimeAnchor(
    val wallMs: Long,
    val elapsedMs: Long,
    val bootCount: Int
)

data class TrustedTimeResult(
    val nowMs: Long,
    val anchor: TimeAnchor
)

/**
 * 防改时间的纯逻辑实现：
 * - 同一开机周期内，如果把系统时间明显调快/调慢，不再信任墙钟，改用单调时钟继续计时；
 * - 重启后重新建立锚点；
 * - 正常的小幅校时（小于容差）直接信任系统时间并刷新锚点。
 */
object TimeAnchorPolicy {

    const val DRIFT_TOLERANCE_MS = 5 * 60 * 1000L

    fun evaluate(
        anchor: TimeAnchor?,
        wallNow: Long,
        elapsedNow: Long,
        bootCount: Int
    ): TrustedTimeResult {
        if (anchor == null || anchor.bootCount != bootCount) {
            return TrustedTimeResult(
                nowMs = wallNow,
                anchor = TimeAnchor(wallNow, elapsedNow, bootCount)
            )
        }

        val elapsedDelta = elapsedNow - anchor.elapsedMs
        val wallDelta = wallNow - anchor.wallMs
        val drift = wallDelta - elapsedDelta

        return if (abs(drift) <= DRIFT_TOLERANCE_MS) {
            TrustedTimeResult(
                nowMs = wallNow,
                anchor = TimeAnchor(wallNow, elapsedNow, bootCount)
            )
        } else {
            // 检测到系统时间被人为修改，以单调递增的 elapsedRealtime 为准
            TrustedTimeResult(
                nowMs = anchor.wallMs + elapsedDelta,
                anchor = anchor
            )
        }
    }
}

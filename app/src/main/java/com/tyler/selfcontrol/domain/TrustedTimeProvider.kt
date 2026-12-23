package com.tyler.selfcontrol.domain

interface TrustedTimeProvider {

    /** 返回防止时间篡改后的当前时间（epoch 毫秒）。 */
    fun trustedNow(wallNow: Long): Long

    /** 没有活动锁定时清除时间锚点。 */
    fun reset()
}

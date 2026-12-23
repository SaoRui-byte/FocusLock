package com.tyler.selfcontrol.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 一个被锁定应用的持久化记录。
 * unlockAt 使用 64 位 epoch 毫秒，支持两年以上甚至更长的锁定时间。
 */
@Entity(tableName = "locked_apps")
data class LockedApp(
    @PrimaryKey val packageName: String,
    val appName: String,
    val lockedAt: Long,
    val unlockAt: Long
)

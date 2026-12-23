package com.tyler.selfcontrol.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * 锁定时间计算（纯逻辑，方便单元测试）。
 */
object LockTime {

    private const val MILLIS_PER_SECOND = 1000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val MINUTES_PER_HOUR = 60L
    private const val HOURS_PER_DAY = 24L
    private const val DAYS_PER_YEAR = 365L
    private const val MIN_DISPLAY_MINUTES = 1L

    /**
     * 按“年/天/小时/分钟”计算解锁时间。
     * 返回 null 表示输入无效或时间溢出。
     */
    @Suppress("LongParameterList")
    fun durationUnlockAt(
        nowMillis: Long,
        years: Int,
        days: Int,
        hours: Int,
        minutes: Int,
        zone: ZoneId
    ): Long? {
        val parts = listOf(years, days, hours, minutes)
        if (parts.any { it < 0 }) return null
        if (parts.all { it == 0 }) return null

        return try {
            val start = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
            val result = start
                .plusYears(years.toLong())
                .plusDays(days.toLong())
                .plusHours(hours.toLong())
                .plusMinutes(minutes.toLong())
            val resultMillis = result.toInstant().toEpochMilli()
            if (resultMillis > nowMillis) resultMillis else null
        } catch (_: Exception) {
            null
        }
    }

    /** 把选中的日期和时间转换为解锁时间戳。 */
    fun dateTimeUnlockAt(date: LocalDate, hour: Int, minute: Int, zone: ZoneId): Long {
        return date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    }

    /** 格式化剩余时间，例如 “1年 23天”“2小时 15分钟”。 */
    fun formatRemaining(remainingMillis: Long): String {
        if (remainingMillis <= 0L) return "即将解锁"

        val totalMinutes = remainingMillis / (SECONDS_PER_MINUTE * MILLIS_PER_SECOND)
        val days = totalMinutes / (MINUTES_PER_HOUR * HOURS_PER_DAY)
        val hours = (totalMinutes % (MINUTES_PER_HOUR * HOURS_PER_DAY)) / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR
        val years = days / DAYS_PER_YEAR
        val remainingDays = days % DAYS_PER_YEAR

        return buildString {
            if (years > 0) {
                append(years).append("年")
                when {
                    remainingDays > 0 -> append(" ").append(remainingDays).append("天")
                    hours > 0 -> append(" ").append(hours).append("小时")
                }
            } else if (days > 0) {
                append(days).append("天")
                if (hours > 0) append(" ").append(hours).append("小时")
            } else if (hours > 0) {
                append(hours).append("小时")
                if (minutes > 0) append(" ").append(minutes).append("分钟")
            } else {
                append(maxOf(MIN_DISPLAY_MINUTES, minutes)).append("分钟")
            }
        }.trim()
    }

    /** 格式化绝对时间，例如 “2028-01-09 10:00”。 */
    fun formatDateTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return DATE_TIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(zone))
    }

    private val DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
}

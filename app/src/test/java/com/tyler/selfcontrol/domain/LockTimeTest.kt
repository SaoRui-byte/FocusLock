package com.tyler.selfcontrol.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class LockTimeTest {

    private val utc = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-16T10:00:00Z").toEpochMilli()

    @Test
    fun `duration supports more than two years`() {
        val unlockAt = LockTime.durationUnlockAt(now, years = 3, days = 0, hours = 0, minutes = 0, zone = utc)

        assertEquals(Instant.parse("2029-12-16T10:00:00Z").toEpochMilli(), unlockAt)
    }

    @Test
    fun `duration combines years days hours minutes`() {
        val unlockAt = LockTime.durationUnlockAt(now, years = 1, days = 2, hours = 3, minutes = 4, zone = utc)

        assertEquals(Instant.parse("2027-12-18T13:04:00Z").toEpochMilli(), unlockAt)
    }

    @Test
    fun `duration rejects zero negative and overflow input`() {
        assertNull(LockTime.durationUnlockAt(now, 0, 0, 0, 0, utc))
        assertNull(LockTime.durationUnlockAt(now, -1, 0, 0, 0, utc))
        assertNull(LockTime.durationUnlockAt(now, 0, 0, 0, -5, utc))
        assertNull(LockTime.durationUnlockAt(now, Int.MAX_VALUE, 0, 0, 0, utc))
    }

    @Test
    fun `combines date and time into epoch millis`() {
        val result = LockTime.dateTimeUnlockAt(
            date = LocalDate.of(2028, 1, 9),
            hour = 10,
            minute = 0,
            zone = utc
        )

        assertEquals(Instant.parse("2028-01-09T10:00:00Z").toEpochMilli(), result)
    }

    @Test
    fun `formats remaining time`() {
        val minute = 60_000L
        val hour = 60 * minute
        val day = 24 * hour

        assertEquals("即将解锁", LockTime.formatRemaining(0))
        assertEquals("1分钟", LockTime.formatRemaining(30_000))
        assertEquals("45分钟", LockTime.formatRemaining(45 * minute))
        assertEquals("2小时 15分钟", LockTime.formatRemaining(2 * hour + 15 * minute))
        assertEquals("5小时", LockTime.formatRemaining(5 * hour))
        assertEquals("3天 4小时", LockTime.formatRemaining(3 * day + 4 * hour))
        assertEquals("1年", LockTime.formatRemaining(365 * day))
        assertEquals("2年 5天", LockTime.formatRemaining(2 * 365 * day + 5 * day))
    }

    @Test
    fun `formats absolute date time`() {
        assertEquals(
            "2028-01-09 10:00",
            LockTime.formatDateTime(Instant.parse("2028-01-09T10:00:00Z").toEpochMilli(), utc)
        )
    }
}

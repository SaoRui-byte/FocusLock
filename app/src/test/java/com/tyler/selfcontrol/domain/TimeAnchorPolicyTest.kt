package com.tyler.selfcontrol.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeAnchorPolicyTest {

    private val baseAnchor = TimeAnchor(wallMs = 1_000_000L, elapsedMs = 50_000L, bootCount = 7)

    @Test
    fun `creates anchor when none exists`() {
        val result = TimeAnchorPolicy.evaluate(
            anchor = null,
            wallNow = 2_000_000L,
            elapsedNow = 10_000L,
            bootCount = 3
        )

        assertEquals(2_000_000L, result.nowMs)
        assertEquals(TimeAnchor(2_000_000L, 10_000L, 3), result.anchor)
    }

    @Test
    fun `re-anchors after reboot`() {
        val result = TimeAnchorPolicy.evaluate(
            anchor = baseAnchor,
            wallNow = 5_000_000L,
            elapsedNow = 1_000L,
            bootCount = 8
        )

        assertEquals(5_000_000L, result.nowMs)
        assertEquals(TimeAnchor(5_000_000L, 1_000L, 8), result.anchor)
    }

    @Test
    fun `normal time progression is trusted and refreshes anchor`() {
        val result = TimeAnchorPolicy.evaluate(
            anchor = baseAnchor,
            wallNow = 1_060_000L,
            elapsedNow = 110_000L,
            bootCount = 7
        )

        assertEquals(1_060_000L, result.nowMs)
        assertEquals(TimeAnchor(1_060_000L, 110_000L, 7), result.anchor)
    }

    @Test
    fun `small clock adjustment within tolerance is trusted`() {
        val result = TimeAnchorPolicy.evaluate(
            anchor = baseAnchor,
            wallNow = 1_060_000L + 30_000L,
            elapsedNow = 110_000L,
            bootCount = 7
        )

        assertEquals(1_090_000L, result.nowMs)
    }

    @Test
    fun `forward clock jump is ignored and monotonic clock is used`() {
        val twoYears = 2L * 365 * 24 * 60 * 60 * 1000

        val result = TimeAnchorPolicy.evaluate(
            anchor = baseAnchor,
            wallNow = 1_000_000L + twoYears + 10_000L,
            elapsedNow = 60_000L,
            bootCount = 7
        )

        assertEquals(1_010_000L, result.nowMs)
        assertEquals(baseAnchor, result.anchor)
    }

    @Test
    fun `backward clock jump is ignored and monotonic clock is used`() {
        val result = TimeAnchorPolicy.evaluate(
            anchor = baseAnchor,
            wallNow = 500_000L,
            elapsedNow = 60_000L,
            bootCount = 7
        )

        assertEquals(1_010_000L, result.nowMs)
        assertEquals(baseAnchor, result.anchor)
    }
}

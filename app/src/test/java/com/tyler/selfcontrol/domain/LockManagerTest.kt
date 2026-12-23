package com.tyler.selfcontrol.domain

import com.tyler.selfcontrol.data.dao.LockedAppDao
import com.tyler.selfcontrol.data.model.LockedApp
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class LockManagerTest {

    private lateinit var dao: LockedAppDao
    private lateinit var enforcer: LockEnforcer
    private lateinit var guard: LockGuard
    private lateinit var timeProvider: TrustedTimeProvider
    private lateinit var manager: LockManager
    private val now = Instant.parse("2026-12-16T10:00:00Z").toEpochMilli()
    private val fixedClock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC)

    @Before
    fun setUp() {
        dao = mockk()
        enforcer = mockk()
        guard = mockk()
        timeProvider = mockk()

        coEvery { dao.getAll() } returns emptyList()
        coEvery { dao.getByPackage(any()) } returns null
        coEvery { dao.count() } returns 0
        coEvery { dao.upsertAll(any()) } returns Unit
        coEvery { dao.deleteByPackage(any()) } returns Unit
        coEvery { dao.getExpired(any()) } returns emptyList()
        every { timeProvider.trustedNow(any()) } returns now
        every { timeProvider.reset() } just Runs
        every { enforcer.isProtectedPackage(any()) } returns false
        every { enforcer.isSuspended(any()) } returns true
        every { enforcer.appLabel(any()) } answers { firstArg() }
        every { enforcer.setDateTimeRestriction(any()) } just Runs
        every { enforcer.setSafeBootRestriction(any()) } just Runs
        every { enforcer.setSelfUninstallBlocked(any()) } just Runs
        every { enforcer.saveBackup(any()) } just Runs
        every { enforcer.loadBackup() } returns emptyMap()
        every { guard.setActive(any()) } just Runs

        manager = LockManager(dao, enforcer, guard, timeProvider, fixedClock)
    }

    @Test
    fun `lock fails when not device owner`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns false

        val outcome = manager.lockApps(listOf(AppInfo("com.example.app", "App")), now + 60_000)

        assertFalse(outcome.isSuccess)
        assertEquals("尚未激活设备所有者", outcome.errorMessage)
        verify(exactly = 0) { enforcer.setSuspended(any(), any()) }
    }

    @Test
    fun `lock rejects unlock time in the past`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true

        val outcome = manager.lockApps(listOf(AppInfo("com.example.app", "App")), now)

        assertFalse(outcome.isSuccess)
        assertEquals("解锁时间必须晚于当前时间", outcome.errorMessage)
    }

    @Test
    fun `lock suspends apps persists record and enables date time restriction`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        val saved = slot<List<LockedApp>>()
        coEvery { dao.upsertAll(capture(saved)) } returns Unit
        coEvery { dao.getAll() } returns listOf(
            LockedApp("com.example.app", "App", now, now + 60_000)
        )

        val unlockAt = now + 3L * 365 * 24 * 60 * 60 * 1000
        val outcome = manager.lockApps(listOf(AppInfo("com.example.app", "App")), unlockAt)

        assertTrue(outcome.isSuccess)
        assertEquals(listOf("com.example.app"), outcome.lockedPackages)
        assertEquals(1, saved.captured.size)
        assertEquals(unlockAt, saved.captured.first().unlockAt)
        assertEquals("App", saved.captured.first().appName)
        verify { enforcer.setSuspended(listOf("com.example.app"), true) }
        verify { enforcer.setDateTimeRestriction(true) }
    }

    @Test
    fun `existing active lock cannot be shortened`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        val existing = LockedApp("com.example.app", "旧名字", lockedAt = now - 1000, unlockAt = now + 10 * 86_400_000)
        coEvery { dao.getByPackage("com.example.app") } returns existing
        val saved = slot<List<LockedApp>>()
        coEvery { dao.upsertAll(capture(saved)) } returns Unit
        coEvery { dao.getAll() } returns listOf(existing)

        val outcome = manager.lockApps(listOf(AppInfo("com.example.app", "新名字")), now + 86_400_000)

        assertTrue(outcome.isSuccess)
        assertEquals(existing.unlockAt, saved.captured.first().unlockAt)
        assertEquals(existing.lockedAt, saved.captured.first().lockedAt)
        assertEquals("新名字", saved.captured.first().appName)
    }

    @Test
    fun `existing active lock can be extended`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        val existing = LockedApp("com.example.app", "App", lockedAt = now - 1000, unlockAt = now + 86_400_000)
        coEvery { dao.getByPackage("com.example.app") } returns existing
        val saved = slot<List<LockedApp>>()
        coEvery { dao.upsertAll(capture(saved)) } returns Unit
        coEvery { dao.getAll() } returns listOf(existing)

        val newUnlockAt = now + 5 * 86_400_000
        val outcome = manager.lockApps(listOf(AppInfo("com.example.app", "App")), newUnlockAt)

        assertTrue(outcome.isSuccess)
        assertEquals(newUnlockAt, saved.captured.first().unlockAt)
    }

    @Test
    fun `protected packages are never locked`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.isProtectedPackage("com.android.settings") } returns true
        io.mockk.every { enforcer.isProtectedPackage("com.example.app") } returns false
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        val saved = slot<List<LockedApp>>()
        coEvery { dao.upsertAll(capture(saved)) } returns Unit
        coEvery { dao.getAll() } returns listOf(
            LockedApp("com.example.app", "App", now, now + 60_000)
        )

        val outcome = manager.lockApps(
            listOf(
                AppInfo("com.android.settings", "设置"),
                AppInfo("com.example.app", "App")
            ),
            now + 60_000
        )

        assertTrue(outcome.isSuccess)
        assertEquals(listOf("com.example.app"), outcome.lockedPackages)
        verify { enforcer.setSuspended(listOf("com.example.app"), true) }
    }

    @Test
    fun `partial suspension failure only saves successful apps`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.setSuspended(any(), true) } returns setOf("com.bad.app")
        val saved = slot<List<LockedApp>>()
        coEvery { dao.upsertAll(capture(saved)) } returns Unit
        coEvery { dao.getAll() } returns listOf(
            LockedApp("com.good.app", "Good", now, now + 60_000)
        )

        val outcome = manager.lockApps(
            listOf(AppInfo("com.good.app", "Good"), AppInfo("com.bad.app", "Bad")),
            now + 60_000
        )

        assertTrue(outcome.isSuccess)
        assertEquals(listOf("com.good.app"), outcome.lockedPackages)
        assertEquals(listOf("com.bad.app"), outcome.failedPackages)
        assertEquals(listOf("com.good.app"), saved.captured.map { it.packageName })
    }

    @Test
    fun `processExpiredLocks unsuspends installed apps and clears records`() = runTest {
        val expired = LockedApp("com.example.app", "App", now - 1000, now - 1)
        coEvery { dao.getExpired(now) } returns listOf(expired)
        io.mockk.every { enforcer.isPackageInstalled("com.example.app") } returns true
        io.mockk.every { enforcer.setSuspended(any(), false) } returns emptySet()
        coEvery { dao.getAll() } returns emptyList()
        coEvery { dao.count() } returns 0

        val count = manager.processExpiredLocks()

        assertEquals(1, count)
        verify { enforcer.setSuspended(listOf("com.example.app"), false) }
        coVerify { dao.deleteByPackage("com.example.app") }
        verify { enforcer.setDateTimeRestriction(false) }
        verify { timeProvider.reset() }
    }

    @Test
    fun `processExpiredLocks removes record for uninstalled app without unsuspending`() = runTest {
        val expired = LockedApp("com.example.app", "App", now - 1000, now - 1)
        coEvery { dao.getExpired(now) } returns listOf(expired)
        io.mockk.every { enforcer.isPackageInstalled("com.example.app") } returns false
        coEvery { dao.getAll() } returns emptyList()
        coEvery { dao.count() } returns 0

        val count = manager.processExpiredLocks()

        assertEquals(1, count)
        verify(exactly = 0) { enforcer.setSuspended(any(), any()) }
        coVerify { dao.deleteByPackage("com.example.app") }
        verify { timeProvider.reset() }
    }

    @Test
    fun `failed unsuspend keeps record for retry`() = runTest {
        val expired = LockedApp("com.example.app", "App", now - 1000, now - 1)
        coEvery { dao.getExpired(now) } returns listOf(expired)
        io.mockk.every { enforcer.isPackageInstalled("com.example.app") } returns true
        io.mockk.every { enforcer.setSuspended(any(), false) } returns setOf("com.example.app")
        coEvery { dao.getAll() } returns listOf(expired)
        coEvery { dao.count() } returns 1

        val count = manager.processExpiredLocks()

        assertEquals(0, count)
        coVerify(exactly = 0) { dao.deleteByPackage(any()) }
        verify(exactly = 0) { timeProvider.reset() }
    }

    @Test
    fun `reinstall of actively locked app re-suspends it`() = runTest {
        val active = LockedApp("com.example.app", "App", now - 1000, now + 60_000)
        coEvery { dao.getByPackage("com.example.app") } returns active
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()

        manager.onPackageInstalled("com.example.app")

        verify { enforcer.setSuspended(listOf("com.example.app"), true) }
        coVerify(exactly = 0) { dao.deleteByPackage(any()) }
    }

    @Test
    fun `reinstall of expired app clears stale record instead of suspending`() = runTest {
        val expired = LockedApp("com.example.app", "App", now - 1000, now - 1)
        coEvery { dao.getByPackage("com.example.app") } returns expired
        coEvery { dao.getAll() } returns emptyList()
        coEvery { dao.count() } returns 0

        manager.onPackageInstalled("com.example.app")

        verify(exactly = 0) { enforcer.setSuspended(any(), any()) }
        coVerify { dao.deleteByPackage("com.example.app") }
        verify { timeProvider.reset() }
    }

    @Test
    fun `getNextExpiry returns earliest future deadline`() = runTest {
        coEvery { dao.getAll() } returns listOf(
            LockedApp("a", "A", now, now - 5),
            LockedApp("b", "B", now, now + 5_000),
            LockedApp("c", "C", now, now + 1_000)
        )

        assertEquals(now + 1_000, manager.getNextExpiry())
    }

    @Test
    fun `reinstall retries suspension until system reports suspended`() = runTest {
        val active = LockedApp("com.example.app", "App", now - 1000, now + 60_000)
        coEvery { dao.getByPackage("com.example.app") } returns active
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        io.mockk.every { enforcer.isSuspended("com.example.app") } returnsMany listOf(false, false, true)

        manager.onPackageInstalled("com.example.app")

        verify(exactly = 3) { enforcer.setSuspended(listOf("com.example.app"), true) }
    }

    @Test
    fun `reapply restores missing locks from device policy backup`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.loadBackup() } returns mapOf(
            "com.example.app" to now + 60_000,
            "com.expired.app" to now - 1
        )
        io.mockk.every { enforcer.isPackageInstalled("com.example.app") } returns true
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        val saved = slot<List<LockedApp>>()
        val all = mutableListOf<LockedApp>()
        coEvery { dao.getAll() } answers { all.toList() }
        coEvery { dao.upsertAll(capture(saved)) } answers { all.addAll(saved.captured) }

        manager.reapplyActiveLocks()

        assertEquals(listOf("com.example.app"), saved.captured.map { it.packageName })
        assertEquals(now + 60_000, saved.captured.first().unlockAt)
        assertEquals("com.example.app", saved.captured.first().appName)
        verify { enforcer.setSuspended(listOf("com.example.app"), true) }
    }

    @Test
    fun `active lock starts guard and expiry stops it`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        val active = LockedApp("com.example.app", "App", now, now + 60_000)
        var stored = listOf(active)
        coEvery { dao.getAll() } answers { stored }

        manager.lockApps(listOf(AppInfo("com.example.app", "App")), now + 60_000)
        verify { guard.setActive(true) }

        stored = emptyList()
        coEvery { dao.getExpired(now) } returns listOf(active.copy(unlockAt = now - 1))
        every { enforcer.isPackageInstalled("com.example.app") } returns true
        io.mockk.every { enforcer.setSuspended(any(), false) } returns emptySet()
        coEvery { dao.count() } returns 0
        manager.processExpiredLocks()
        verify { guard.setActive(false) }
    }

    @Test
    fun `active lock enables safe boot and self uninstall restrictions`() = runTest {
        io.mockk.every { enforcer.isDeviceOwner() } returns true
        io.mockk.every { enforcer.setSuspended(any(), true) } returns emptySet()
        coEvery { dao.getAll() } returns listOf(
            LockedApp("com.example.app", "App", now, now + 60_000)
        )

        manager.lockApps(listOf(AppInfo("com.example.app", "App")), now + 60_000)

        verify { enforcer.setSafeBootRestriction(true) }
        verify { enforcer.setSelfUninstallBlocked(true) }
        verify { enforcer.saveBackup(mapOf("com.example.app" to now + 60_000)) }
    }
}

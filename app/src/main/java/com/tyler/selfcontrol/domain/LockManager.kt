package com.tyler.selfcontrol.domain

import com.tyler.selfcontrol.data.dao.LockedAppDao
import com.tyler.selfcontrol.data.model.LockedApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** 待锁定应用的简单信息。 */
data class AppInfo(
    val packageName: String,
    val appName: String
)

/** 一次锁定操作的结果。 */
data class LockOutcome(
    val lockedPackages: List<String>,
    val failedPackages: List<String>,
    val errorMessage: String? = null
) {
    val isSuccess: Boolean get() = errorMessage == null && lockedPackages.isNotEmpty()
}

/**
 * FocusLock 的核心业务逻辑：锁定、到期解锁、重装自动封禁、重启恢复、时间限制。
 */
@Singleton
class LockManager @Inject constructor(
    private val lockedAppDao: LockedAppDao,
    private val enforcer: LockEnforcer,
    private val guard: LockGuard,
    private val timeProvider: TrustedTimeProvider,
    private val clock: Clock
) {

    fun observeLocks(): Flow<List<LockedApp>> = lockedAppDao.observeAll()

    fun isDeviceOwner(): Boolean = enforcer.isDeviceOwner()

    fun isProtectedPackage(packageName: String): Boolean = enforcer.isProtectedPackage(packageName)

    /** 当前可信时间（已处理系统时间篡改）。 */
    fun trustedNow(): Long = timeProvider.trustedNow(clock.millis())

    /**
     * 锁定一组应用。
     * 已有锁定只能延长，不能被更短的锁定时间覆盖。
     */
    suspend fun lockApps(apps: List<AppInfo>, unlockAtMillis: Long): LockOutcome {
        val validationError = validateRequest(apps, unlockAtMillis)
        if (validationError != null) {
            return LockOutcome(emptyList(), emptyList(), validationError)
        }

        val now = trustedNow()
        val candidates = apps
            .filter { !enforcer.isProtectedPackage(it.packageName) }
            .distinctBy { it.packageName }
        val failed = enforcer.setSuspended(candidates.map { it.packageName }, true)
        val locked = candidates.filter { it.packageName !in failed }

        return when {
            candidates.isEmpty() ->
                LockOutcome(emptyList(), emptyList(), "没有可锁定的应用")

            locked.isEmpty() ->
                LockOutcome(emptyList(), failed.toList(), "锁定失败，请检查应用是否可被挂起")

            else -> {
                val records = locked.map { app ->
                    val existing = lockedAppDao.getByPackage(app.packageName)
                    if (existing != null && existing.unlockAt > now) {
                        existing.copy(
                            appName = app.appName,
                            unlockAt = maxOf(existing.unlockAt, unlockAtMillis)
                        )
                    } else {
                        LockedApp(
                            packageName = app.packageName,
                            appName = app.appName,
                            lockedAt = now,
                            unlockAt = unlockAtMillis
                        )
                    }
                }
                lockedAppDao.upsertAll(records)
                saveBackup()
                syncRestrictions()
                LockOutcome(
                    lockedPackages = locked.map { it.packageName },
                    failedPackages = failed.toList()
                )
            }
        }
    }

    private suspend fun validateRequest(apps: List<AppInfo>, unlockAtMillis: Long): String? {
        if (!enforcer.isDeviceOwner()) {
            return "尚未激活设备所有者"
        }
        if (unlockAtMillis <= trustedNow()) {
            return "解锁时间必须晚于当前时间"
        }
        if (apps.isEmpty()) {
            return "没有可锁定的应用"
        }
        return null
    }

    /**
     * 解锁所有已到期应用，返回本次处理的到期记录数。
     */
    suspend fun processExpiredLocks(): Int {
        val now = trustedNow()
        val expired = lockedAppDao.getExpired(now)
        if (expired.isEmpty()) {
            syncRestrictions()
            return 0
        }

        val installed = expired
            .map { it.packageName }
            .filter { enforcer.isPackageInstalled(it) }
        val failed = if (installed.isNotEmpty()) {
            enforcer.setSuspended(installed, false)
        } else {
            emptySet()
        }

        var unlockedCount = 0
        for (app in expired) {
            val stillInstalled = app.packageName in installed
            if (!stillInstalled || app.packageName !in failed) {
                lockedAppDao.deleteByPackage(app.packageName)
                unlockedCount++
            }
        }

        saveBackup()
        syncRestrictions()
        if (lockedAppDao.count() == 0) {
            timeProvider.reset()
        }
        return unlockedCount
    }

    /**
     * 重启、进程重建或 FocusLock 自身更新后，重新应用所有有效锁定。
     * 若应用数据被清空，则从系统侧的 DevicePolicyManager 备份中恢复锁定记录。
     */
    suspend fun reapplyActiveLocks() {
        processExpiredLocks()
        restoreFromBackup()
        val now = trustedNow()
        val active = lockedAppDao.getAll().filter {
            it.unlockAt > now && enforcer.isPackageInstalled(it.packageName)
        }
        if (active.isNotEmpty()) {
            suspendWithConfirmation(active.map { it.packageName })
        }
        saveBackup()
        syncRestrictions()
    }

    /**
     * 目标应用重新安装/更新后自动重新挂起；若锁定已过期则清理记录。
     * 会反复确认直到系统报告应用已处于挂起状态。
     */
    suspend fun onPackageInstalled(packageName: String) {
        val lock = lockedAppDao.getByPackage(packageName) ?: return
        val now = trustedNow()
        if (lock.unlockAt <= now) {
            lockedAppDao.deleteByPackage(packageName)
            saveBackup()
            syncRestrictions()
            if (lockedAppDao.count() == 0) {
                timeProvider.reset()
            }
            return
        }
        suspendWithConfirmation(listOf(packageName))
    }

    /** 返回最早一个未到期的解锁时间，没有则返回 null。 */
    suspend fun getNextExpiry(): Long? {
        val now = trustedNow()
        return lockedAppDao.getAll()
            .filter { it.unlockAt > now }
            .minOfOrNull { it.unlockAt }
    }

    /**
     * 挂起并确认系统确实生效；未生效时短暂重试，避免新安装应用存在可启动窗口。
     */
    private suspend fun suspendWithConfirmation(packages: List<String>) {
        var pending = packages
        var attempt = 0
        while (pending.isNotEmpty() && attempt < SUSPENSION_CONFIRM_ATTEMPTS) {
            val failed = enforcer.setSuspended(pending, true)
            pending = pending.filter { pkg ->
                pkg in failed || !enforcer.isSuspended(pkg)
            }
            attempt++
            if (pending.isNotEmpty() && attempt < SUSPENSION_CONFIRM_ATTEMPTS) {
                delay(SUSPENSION_CONFIRM_DELAY_MS)
            }
        }
    }

    /**
     * 用系统侧备份补齐本地数据库缺失的锁定记录（应用数据被清空后的恢复路径）。
     */
    private suspend fun restoreFromBackup() {
        val now = trustedNow()
        val backup = enforcer.loadBackup().filter { it.value > now }
        if (backup.isEmpty()) return

        val existing = lockedAppDao.getAll().map { it.packageName }.toSet()
        val missing = backup.filterKeys { it !in existing }
        if (missing.isEmpty()) return

        val records = missing.map { (packageName, unlockAt) ->
            LockedApp(
                packageName = packageName,
                appName = enforcer.appLabel(packageName),
                lockedAt = now,
                unlockAt = unlockAt
            )
        }
        lockedAppDao.upsertAll(records)
    }

    /** 把当前有效锁定记录同步到系统侧备份。 */
    private suspend fun saveBackup() {
        val now = trustedNow()
        val entries = lockedAppDao.getAll()
            .filter { it.unlockAt > now }
            .associate { it.packageName to it.unlockAt }
        enforcer.saveBackup(entries)
    }

    /** 有活跃锁定时启用时间/安全模式/防卸载限制；全部到期后解除。 */
    private suspend fun syncRestrictions() {
        val now = trustedNow()
        val hasActiveLock = lockedAppDao.getAll().any { it.unlockAt > now }
        enforcer.setDateTimeRestriction(hasActiveLock)
        enforcer.setSafeBootRestriction(hasActiveLock)
        enforcer.setSelfUninstallBlocked(hasActiveLock)
        guard.setActive(hasActiveLock)
    }

    private companion object {
        const val SUSPENSION_CONFIRM_ATTEMPTS = 4
        const val SUSPENSION_CONFIRM_DELAY_MS = 150L
    }
}

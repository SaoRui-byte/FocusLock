package com.tyler.selfcontrol.domain

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.UserManager
import android.util.Log
import com.tyler.selfcontrol.receiver.SelfControlDeviceAdminReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 基于 Device Owner 的系统级锁定实现。
 * 只对选中的应用调用 setPackagesSuspended，不触碰其他应用或系统设置。
 */
@Singleton
class AndroidLockEnforcer @Inject constructor(
    @ApplicationContext private val context: Context
) : LockEnforcer {

    private val devicePolicyManager: DevicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    private val adminComponent = ComponentName(context, SelfControlDeviceAdminReceiver::class.java)

    private val ownPackage: String = context.packageName

    override fun isDeviceOwner(): Boolean = devicePolicyManager.isDeviceOwnerApp(ownPackage)

    override fun isProtectedPackage(packageName: String): Boolean =
        ProtectedPackages.isProtected(packageName, ownPackage)

    override fun isPackageInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    override fun setSuspended(packages: Collection<String>, suspended: Boolean): Set<String> {
        val targets = packages
            .filter { !isProtectedPackage(it) }
            .distinct()

        if (targets.isEmpty()) return emptySet()
        if (!isDeviceOwner()) return targets.toSet()

        return try {
            devicePolicyManager.setPackagesSuspended(
                adminComponent,
                targets.toTypedArray(),
                suspended
            ).toSet()
        } catch (e: SecurityException) {
            Log.e(TAG, "Failed to change suspension state to $suspended", e)
            targets.toSet()
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Failed to change suspension state to $suspended", e)
            targets.toSet()
        }
    }

    override fun isSuspended(packageName: String): Boolean {
        if (!isDeviceOwner()) return false
        return try {
            devicePolicyManager.isPackageSuspended(adminComponent, packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    override fun appLabel(packageName: String): String {
        return try {
            val info = context.packageManager.getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0)
            )
            context.packageManager.getApplicationLabel(info).toString().ifBlank { packageName }
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    override fun setDateTimeRestriction(enabled: Boolean) {
        updateUserRestriction(UserManager.DISALLOW_CONFIG_DATE_TIME, enabled)
    }

    override fun setSafeBootRestriction(enabled: Boolean) {
        updateUserRestriction(UserManager.DISALLOW_SAFE_BOOT, enabled)
    }

    override fun setSelfUninstallBlocked(blocked: Boolean) {
        if (!isDeviceOwner()) return
        try {
            devicePolicyManager.setUninstallBlocked(adminComponent, ownPackage, blocked)
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to update self uninstall block", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Failed to update self uninstall block", e)
        }
    }

    override fun saveBackup(entries: Map<String, Long>) {
        if (!isDeviceOwner()) return
        val payload = entries.entries.joinToString(SEPARATOR_ENTRY) { "${it.key}$FIELD_SEPARATOR${it.value}" }
        val bundle = Bundle().apply { putString(KEY_BACKUP, payload) }
        try {
            devicePolicyManager.setApplicationRestrictions(adminComponent, ownPackage, bundle)
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to save lock backup", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Failed to save lock backup", e)
        }
    }

    override fun loadBackup(): Map<String, Long> {
        if (!isDeviceOwner()) return emptyMap()
        return try {
            val payload = devicePolicyManager
                .getApplicationRestrictions(adminComponent, ownPackage)
                ?.getString(KEY_BACKUP)
                ?.takeIf { it.isNotBlank() }
                ?: return emptyMap()
            payload.split(SEPARATOR_ENTRY)
                .mapNotNull { entry ->
                    val separatorIndex = entry.indexOf(FIELD_SEPARATOR)
                    if (separatorIndex <= 0) return@mapNotNull null
                    val packageName = entry.substring(0, separatorIndex)
                    val unlockAt = entry.substring(separatorIndex + 1).toLongOrNull()
                        ?: return@mapNotNull null
                    packageName to unlockAt
                }
                .toMap()
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to load lock backup", e)
            emptyMap()
        }
    }

    private fun updateUserRestriction(restriction: String, enabled: Boolean) {
        if (!isDeviceOwner()) return
        try {
            if (enabled) {
                devicePolicyManager.addUserRestriction(adminComponent, restriction)
            } else {
                devicePolicyManager.clearUserRestriction(adminComponent, restriction)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to update user restriction $restriction", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Failed to update user restriction $restriction", e)
        }
    }

    private companion object {
        const val TAG = "AndroidLockEnforcer"
        const val KEY_BACKUP = "focuslock_backup"
        const val SEPARATOR_ENTRY = "\n"
        const val FIELD_SEPARATOR = "|"
    }
}

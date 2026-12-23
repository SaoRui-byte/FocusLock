package com.tyler.selfcontrol.domain

/**
 * 对系统锁定能力的抽象，便于单元测试中替换为假实现。
 */
interface LockEnforcer {

    fun isDeviceOwner(): Boolean

    fun isProtectedPackage(packageName: String): Boolean

    fun isPackageInstalled(packageName: String): Boolean

    /**
     * 修改应用的挂起状态。
     * @return 操作失败的包名集合
     */
    fun setSuspended(packages: Collection<String>, suspended: Boolean): Set<String>

    /**
     * 查询应用当前是否处于系统挂起状态。
     */
    fun isSuspended(packageName: String): Boolean

    /**
     * 获取应用的显示名称；应用未安装或读取失败时退回包名。
     */
    fun appLabel(packageName: String): String

    /**
     * 锁定期间禁止用户在系统设置中手动修改日期时间。
     */
    fun setDateTimeRestriction(enabled: Boolean)

    /**
     * 锁定期间禁止进入安全模式，避免通过安全模式绕过锁定。
     */
    fun setSafeBootRestriction(enabled: Boolean)

    /**
     * 禁止卸载 FocusLock 自身。
     */
    fun setSelfUninstallBlocked(blocked: Boolean)

    /**
     * 把锁定记录同步备份到系统侧存储（清除应用数据后仍可恢复）。
     */
    fun saveBackup(entries: Map<String, Long>)

    /**
     * 读取系统侧备份的锁定记录（包名 -> 解锁时间）。
     */
    fun loadBackup(): Map<String, Long>
}

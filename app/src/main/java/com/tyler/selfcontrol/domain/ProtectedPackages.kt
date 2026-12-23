package com.tyler.selfcontrol.domain

/**
 * 系统关键应用保护名单：这些包永远不允许挂起，避免影响系统正常功能。
 */
object ProtectedPackages {

    private val CRITICAL_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.shell",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.miui.home",
        "com.miui.securitycenter",
        "com.miui.securitycore",
        "com.miui.packageinstaller"
    )

    fun isProtected(packageName: String, ownPackage: String): Boolean {
        return packageName == ownPackage ||
            packageName in CRITICAL_PACKAGES ||
            packageName.startsWith("com.android.providers.")
    }
}

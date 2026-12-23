package com.tyler.selfcontrol.domain

/**
 * 锁定期内的轻量守护：让 FocusLock 进程保持存活，从而及时收到系统装包广播。
 * Android 15 会跳过后台应用的静态接收器，必须依靠前台服务注册动态接收器。
 */
interface LockGuard {

    /** 有活跃锁定时启动守护，全部到期后停止。 */
    fun setActive(active: Boolean)
}

/** 跨组件共享的守护运行状态，避免重复启动前台服务。 */
object LockGuardState {
    @Volatile
    var active: Boolean = false
}

package com.tyler.selfcontrol.di

import com.tyler.selfcontrol.domain.AndroidLockEnforcer
import com.tyler.selfcontrol.domain.AndroidLockGuard
import com.tyler.selfcontrol.domain.LockEnforcer
import com.tyler.selfcontrol.domain.LockGuard
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LockModule {

    @Binds
    @Singleton
    abstract fun bindLockEnforcer(impl: AndroidLockEnforcer): LockEnforcer

    @Binds
    @Singleton
    abstract fun bindLockGuard(impl: AndroidLockGuard): LockGuard
}

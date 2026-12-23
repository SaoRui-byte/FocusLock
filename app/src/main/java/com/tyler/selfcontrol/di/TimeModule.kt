package com.tyler.selfcontrol.di

import com.tyler.selfcontrol.domain.TimeGuard
import com.tyler.selfcontrol.domain.TrustedTimeProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TimeModule {

    @Binds
    @Singleton
    abstract fun bindTrustedTimeProvider(impl: TimeGuard): TrustedTimeProvider
}

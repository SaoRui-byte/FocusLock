package com.tyler.selfcontrol.di

import android.content.Context
import androidx.room.Room
import com.tyler.selfcontrol.data.dao.LockedAppDao
import com.tyler.selfcontrol.data.database.FocusLockDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusLockDatabase {
        return Room.databaseBuilder(
            context,
            FocusLockDatabase::class.java,
            FocusLockDatabase.DATABASE_NAME
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideLockedAppDao(database: FocusLockDatabase): LockedAppDao {
        return database.lockedAppDao()
    }
}

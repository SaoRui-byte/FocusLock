package com.tyler.selfcontrol.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tyler.selfcontrol.data.dao.LockedAppDao
import com.tyler.selfcontrol.data.model.LockedApp

@Database(
    entities = [LockedApp::class],
    version = 1,
    exportSchema = false
)
abstract class FocusLockDatabase : RoomDatabase() {

    abstract fun lockedAppDao(): LockedAppDao

    companion object {
        const val DATABASE_NAME = "focuslock_db"
    }
}

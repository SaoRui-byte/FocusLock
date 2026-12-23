package com.tyler.selfcontrol.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.tyler.selfcontrol.data.model.LockedApp
import kotlinx.coroutines.flow.Flow

@Dao
interface LockedAppDao {

    @Query("SELECT * FROM locked_apps ORDER BY unlockAt ASC")
    fun observeAll(): Flow<List<LockedApp>>

    @Query("SELECT * FROM locked_apps ORDER BY unlockAt ASC")
    suspend fun getAll(): List<LockedApp>

    @Query("SELECT * FROM locked_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): LockedApp?

    @Query("SELECT * FROM locked_apps WHERE unlockAt <= :now")
    suspend fun getExpired(now: Long): List<LockedApp>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<LockedApp>)

    @Query("DELETE FROM locked_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("SELECT COUNT(*) FROM locked_apps")
    suspend fun count(): Int
}

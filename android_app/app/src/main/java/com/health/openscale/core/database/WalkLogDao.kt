package com.health.openscale.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.health.openscale.core.data.WalkLog
import kotlinx.coroutines.flow.Flow

@Dao
interface WalkLogDao {
    @Query("SELECT * FROM WalkLog WHERE userId = :userId ORDER BY epochDay DESC")
    fun observe(userId: Int): Flow<List<WalkLog>>

    @Query("SELECT EXISTS(SELECT 1 FROM WalkLog WHERE userId = :userId AND epochDay = :epochDay)")
    fun observeHasEntry(userId: Int, epochDay: Long): Flow<Boolean>

    @Upsert
    suspend fun save(entry: WalkLog)

    @Query("DELETE FROM WalkLog WHERE userId = :userId AND epochDay = :epochDay")
    suspend fun delete(userId: Int, epochDay: Long)
}

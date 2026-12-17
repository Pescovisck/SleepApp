package com.sleepapp.rhythm.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(e: SessionEntity)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM sessions WHERE endMillis >= :fromMillis ORDER BY startMillis ASC")
    fun observeSince(fromMillis: Long): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE syncedAtMillis IS NULL ORDER BY startMillis ASC")
    suspend fun pending(): List<SessionEntity>

    @Query("UPDATE sessions SET syncedAtMillis = :at WHERE id = :id")
    suspend fun markSynced(id: String, at: Long)
}

@Dao
interface SignalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(e: SignalEntity)

    @Query("DELETE FROM signals WHERE atMillis < :beforeMillis")
    suspend fun deleteBefore(beforeMillis: Long)

    @Query("SELECT * FROM signals ORDER BY atMillis ASC")
    suspend fun all(): List<SignalEntity>
}

@Database(entities = [SessionEntity::class, SignalEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun signalDao(): SignalDao
}

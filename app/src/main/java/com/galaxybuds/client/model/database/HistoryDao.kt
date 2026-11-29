package com.galaxybuds.client.model.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Timestamp ties during packet bursts made "latest" ambiguous and could evict
 * a newer row sharing the same second; ordering by the autoincrement id is
 * strictly monotonic.
 */
@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY id DESC")
    fun getAll(): Flow<List<HistoryRecord>>

    @Insert
    suspend fun insert(record: HistoryRecord): Unit

    @Query("DELETE FROM history")
    suspend fun deleteAll(): Unit

    @Query("SELECT * FROM history ORDER BY id DESC LIMIT 1")
    suspend fun getLatest(): HistoryRecord?

    /**
     * Keeps only the newest [limit] rows. Status packets arrive every few seconds
     * and were all persisted, so the table grew without bound.
     */
    @Query(
        """
        DELETE FROM history
        WHERE id NOT IN (
            SELECT id FROM history ORDER BY id DESC LIMIT :limit
        )
        """
    )
    suspend fun trimTo(limit: Int): Int
}

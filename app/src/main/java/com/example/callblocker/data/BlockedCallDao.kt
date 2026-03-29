package com.example.callblocker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow


@Dao
interface BlockedCallDao {
    /** Returns at most 200 most recent blocked calls for UI display */
    @Query("SELECT * FROM blocked_calls ORDER BY timestamp DESC LIMIT 200")
    fun getAll(): Flow<List<BlockedCall>>


    @Insert
    suspend fun insert(

        call: BlockedCall
    )

    /** Total count of all blocked calls (no LIMIT — may differ from [getAll] size). */
    @Query("SELECT COUNT(*) FROM blocked_calls")
    fun getCount(): Flow<Int>

    /**
     * Returns up to 1000 distinct blocked numbers for system call log cleanup.
     * If more than 1000 distinct numbers exist, excess entries will not be cleaned
     * from the system call log during [com.example.callblocker.ui.MainViewModel.clearHistory].
     */
    @Query("SELECT DISTINCT number FROM blocked_calls LIMIT 1000")
    suspend fun getAllNumbers(): List<String>

    /**
     *
     */
    @Query("DELETE FROM blocked_calls")
    suspend fun deleteAll()


    @Query("DELETE FROM blocked_calls WHERE timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(

        cutoffTimestamp: Long
    )
}

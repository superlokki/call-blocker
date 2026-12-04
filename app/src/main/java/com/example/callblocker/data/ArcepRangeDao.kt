package com.example.callblocker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ArcepRangeDao {

    @Query("SELECT COUNT(*) FROM arcep_ranges")
    fun getCount(): Flow<Int>

    @Query(
        "SELECT * FROM arcep_ranges " +
            "WHERE :normalizedNumber >= rangeStart AND :normalizedNumber <= rangeEnd " +
            "LIMIT 1"
    )
    suspend fun findMatchingRange(normalizedNumber: String): ArcepRange?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(ranges: List<ArcepRange>)

    @Query("DELETE FROM arcep_ranges")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(ranges: List<ArcepRange>) {
        deleteAll()
        insertAll(ranges)
    }
}

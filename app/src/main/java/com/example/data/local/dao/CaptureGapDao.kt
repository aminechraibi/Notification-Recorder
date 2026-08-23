package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.CaptureGapEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CaptureGapDao {

    @Query("SELECT * FROM capture_gaps ORDER BY disconnectedAt DESC")
    fun getAllGaps(): Flow<List<CaptureGapEntity>>

    @Query("SELECT COUNT(*) FROM capture_gaps")
    fun observeGapCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM capture_gaps")
    suspend fun getGapCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGap(gap: CaptureGapEntity): Long

    @Query("DELETE FROM capture_gaps")
    suspend fun clearGaps()
}

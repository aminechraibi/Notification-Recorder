package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.ExclusionRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExclusionRuleDao {

    @Query("SELECT * FROM exclusion_rules ORDER BY createdAt DESC")
    fun observeAllRules(): Flow<List<ExclusionRuleEntity>>

    @Query("SELECT * FROM exclusion_rules ORDER BY createdAt DESC")
    suspend fun getAllRules(): List<ExclusionRuleEntity>

    @Query("SELECT * FROM exclusion_rules WHERE isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabledRules(): List<ExclusionRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: ExclusionRuleEntity): Long

    @Update
    suspend fun updateRule(rule: ExclusionRuleEntity)

    @Query("UPDATE exclusion_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setRuleEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM exclusion_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)

    @Query("DELETE FROM exclusion_rules")
    suspend fun deleteAllRules()
}

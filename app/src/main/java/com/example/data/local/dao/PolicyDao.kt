package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.AppPolicyEntity
import com.example.data.local.entity.ChatPolicyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PolicyDao {

    @Query("SELECT * FROM app_policies")
    fun getAllAppPolicies(): Flow<List<AppPolicyEntity>>

    @Query("SELECT * FROM app_policies WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppPolicy(packageName: String): AppPolicyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateAppPolicy(policy: AppPolicyEntity)

    @Query("DELETE FROM app_policies WHERE packageName = :packageName")
    suspend fun deleteAppPolicy(packageName: String)

    @Query("SELECT * FROM chat_policies")
    fun getAllChatPolicies(): Flow<List<ChatPolicyEntity>>

    @Query("SELECT * FROM chat_policies WHERE packageName = :packageName")
    fun getChatPoliciesForPackage(packageName: String): Flow<List<ChatPolicyEntity>>

    @Query("SELECT * FROM chat_policies WHERE packageName = :packageName AND conversationId = :conversationId LIMIT 1")
    suspend fun getChatPolicy(packageName: String, conversationId: String): ChatPolicyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateChatPolicy(policy: ChatPolicyEntity)

    @Query("DELETE FROM chat_policies WHERE id = :id")
    suspend fun deleteChatPolicy(id: String)
}

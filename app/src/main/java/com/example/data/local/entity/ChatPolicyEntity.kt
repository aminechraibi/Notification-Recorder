package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.ChatPolicy
import com.example.domain.model.RecordingPolicy

@Entity(
    tableName = "chat_policies",
    indices = [
        Index("packageName"),
        Index("conversationId")
    ]
)
data class ChatPolicyEntity(
    @PrimaryKey
    val id: String, // packageName_conversationId
    val packageName: String,
    val conversationId: String,
    val conversationName: String,
    val policy: String, // "PERMANENT", "TEMPORARY", "IGNORE"
    val retentionDurationHours: Long = 168
) {
    fun toDomain(): ChatPolicy {
        return ChatPolicy(
            id = id,
            packageName = packageName,
            conversationId = conversationId,
            conversationName = conversationName,
            policy = RecordingPolicy.fromString(policy),
            retentionDurationHours = retentionDurationHours
        )
    }

    companion object {
        fun fromDomain(chatPolicy: ChatPolicy): ChatPolicyEntity {
            return ChatPolicyEntity(
                id = chatPolicy.id,
                packageName = chatPolicy.packageName,
                conversationId = chatPolicy.conversationId,
                conversationName = chatPolicy.conversationName,
                policy = chatPolicy.policy.name,
                retentionDurationHours = chatPolicy.retentionDurationHours
            )
        }
    }
}

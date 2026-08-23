package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.AppPolicy
import com.example.domain.model.RecordingPolicy

@Entity(tableName = "app_policies")
data class AppPolicyEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val policy: String, // "PERMANENT", "TEMPORARY", "IGNORE"
    val retentionDurationHours: Long = 168
) {
    fun toDomain(): AppPolicy {
        return AppPolicy(
            packageName = packageName,
            appName = appName,
            policy = RecordingPolicy.fromString(policy),
            retentionDurationHours = retentionDurationHours
        )
    }

    companion object {
        fun fromDomain(appPolicy: AppPolicy): AppPolicyEntity {
            return AppPolicyEntity(
                packageName = appPolicy.packageName,
                appName = appPolicy.appName,
                policy = appPolicy.policy.name,
                retentionDurationHours = appPolicy.retentionDurationHours
            )
        }
    }
}

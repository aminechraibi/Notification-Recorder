package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.ExclusionMatchType
import com.example.domain.model.ExclusionRule

@Entity(
    tableName = "exclusion_rules",
    indices = [Index("packageName"), Index("isEnabled")]
)
data class ExclusionRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val pattern: String,
    val matchType: String = ExclusionMatchType.KEYWORD.name,
    val packageName: String? = null,
    val description: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): ExclusionRule {
        return ExclusionRule(
            id = id,
            pattern = pattern,
            matchType = ExclusionMatchType.fromString(matchType),
            packageName = packageName,
            description = description,
            isEnabled = isEnabled,
            createdAt = createdAt
        )
    }

    companion object {
        fun fromDomain(rule: ExclusionRule): ExclusionRuleEntity {
            return ExclusionRuleEntity(
                id = rule.id,
                pattern = rule.pattern.trim(),
                matchType = rule.matchType.name,
                packageName = rule.packageName?.takeIf { it.isNotBlank() },
                description = rule.description.trim(),
                isEnabled = rule.isEnabled,
                createdAt = rule.createdAt
            )
        }
    }
}

package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.CaptureGap

@Entity(tableName = "capture_gaps")
data class CaptureGapEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val disconnectedAt: Long,
    val reconnectedAt: Long,
    val durationMs: Long,
    val reason: String = "Service Disconnected"
) {
    fun toDomain(): CaptureGap {
        return CaptureGap(
            id = id,
            disconnectedAt = disconnectedAt,
            reconnectedAt = reconnectedAt,
            durationMs = durationMs,
            reason = reason
        )
    }

    companion object {
        fun fromDomain(gap: CaptureGap): CaptureGapEntity {
            return CaptureGapEntity(
                id = gap.id,
                disconnectedAt = gap.disconnectedAt,
                reconnectedAt = gap.reconnectedAt,
                durationMs = gap.durationMs,
                reason = gap.reason
            )
        }
    }
}

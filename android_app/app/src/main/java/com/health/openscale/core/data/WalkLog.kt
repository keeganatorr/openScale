package com.health.openscale.core.data

import androidx.room.Entity
import androidx.room.ForeignKey

/** One response per profile and local calendar day. Zero minutes means the walk was skipped. */
@Entity(
    primaryKeys = ["userId", "epochDay"],
    foreignKeys = [ForeignKey(
        entity = User::class,
        parentColumns = ["id"],
        childColumns = ["userId"],
        onDelete = ForeignKey.CASCADE,
    )],
)
data class WalkLog(
    val userId: Int,
    val epochDay: Long,
    val minutes: Int,
    val activeKilojoules: Double?,
) {
    companion object {
        const val GOAL_MINUTES = 60
        const val MAX_MINUTES = 24 * 60

        /** Moderate, level walking (2024 Adult Compendium, code 17190), minus resting energy. */
        fun estimateActiveKilojoules(minutes: Int, weightKg: Double?): Double? {
            if (minutes == 0) return 0.0
            if (weightKg == null || !weightKg.isFinite() || weightKg <= 0) return null
            return (3.8 - 1.0) * weightKg * (minutes / 60.0) * 4.184
        }
    }
}

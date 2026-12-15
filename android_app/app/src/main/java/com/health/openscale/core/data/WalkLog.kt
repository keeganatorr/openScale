package com.health.openscale.core.data

import androidx.room.ColumnInfo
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
    @ColumnInfo(defaultValue = "'MODERATE'") val pace: WalkPace = WalkPace.MODERATE,
    val estimateWeightKg: Double? = null,
) {
    companion object {
        const val GOAL_MINUTES = 60
        const val MAX_MINUTES = 24 * 60

        /** Estimated energy above rest while walking on level ground. */
        fun estimateActiveKilojoules(minutes: Int, weightKg: Double?, pace: WalkPace = WalkPace.MODERATE): Double? {
            if (minutes == 0) return 0.0
            if (minutes !in 1..MAX_MINUTES || weightKg == null || !weightKg.isFinite() || weightKg <= 0) return null
            return (pace.met - 1.0) * weightKg * (minutes / 60.0) * 4.184
        }
    }
}

/** Level, firm-surface walking from the 2024 Adult Compendium (17152, 17190, 17200). */
enum class WalkPace(val met: Double) {
    SLOW(2.8),
    MODERATE(3.8),
    BRISK(4.8),
}

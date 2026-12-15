package com.health.openscale.core.model

import com.health.openscale.core.data.WalkLog
import com.health.openscale.core.data.WalkPace
import kotlin.math.expm1
import kotlin.math.ln

/** An approximate adult scenario for adding regular walks to a weight-stable routine. */
object WalkWeightProjection {
    private const val DAILY_MAINTENANCE_KJ_PER_KG = 100.0
    private const val BASELINE_HALF_TIME_DAYS = 365.25

    data class Point(val weeks: Int, val lossKg: Double, val weightKg: Double)

    fun estimate(
        startingWeightKg: Double,
        minutesPerWalk: Int,
        walksPerWeek: Int,
        pace: WalkPace,
        weeks: Int,
    ): Point? {
        if (!startingWeightKg.isFinite() || startingWeightKg <= 0 || walksPerWeek !in 0..7 || weeks < 0) return null
        val energyPerKg = WalkLog.estimateActiveKilojoules(minutesPerWalk, weightKg = 1.0, pace = pace) ?: return null
        val addedDailyKjPerKg = energyPerKg * walksPerWeek / 7.0

        // Linearize around the starting weight using Hall et al. (Lancet 2011, PMC3880593).
        // Baseline maintenance needs fall by ~100 kJ/day per kg lost. The added walks also
        // cost less as weight falls, so both terms close the gap toward a new steady weight.
        val slope = DAILY_MAINTENANCE_KJ_PER_KG + addedDailyKjPerKg
        val eventualLossFraction = addedDailyKjPerKg / slope
        val elapsedFraction = -expm1(-ln(2.0) * (7.0 * weeks / BASELINE_HALF_TIME_DAYS) *
            (slope / DAILY_MAINTENANCE_KJ_PER_KG))
        val lossKg = startingWeightKg * (eventualLossFraction * elapsedFraction)
        return Point(weeks, lossKg, startingWeightKg - lossKg)
    }
}

package com.health.openscale.core.model

import com.google.common.truth.Truth.assertThat
import com.health.openscale.core.data.WalkPace
import org.junit.Test

class WalkWeightProjectionTest {
    @Test
    fun forecastsTheAmountLostAndRemainingWeightOverTime() {
        val month = WalkWeightProjection.estimate(80.0, 60, 7, WalkPace.MODERATE, weeks = 4)!!
        val quarter = WalkWeightProjection.estimate(80.0, 60, 7, WalkPace.MODERATE, weeks = 12)!!
        val year = WalkWeightProjection.estimate(80.0, 60, 7, WalkPace.MODERATE, weeks = 52)!!
        assertThat(month.lossKg).isWithin(0.01).of(0.48)
        assertThat(quarter.lossKg).isWithin(0.01).of(1.37)
        assertThat(year.lossKg).isWithin(0.01).of(4.51)
        assertThat(year.weightKg).isWithin(0.01).of(75.49)
        assertThat(quarter.lossKg - month.lossKg).isLessThan(2 * month.lossKg)
    }

    @Test
    fun changingWalkFrequencyOrPaceChangesTheForecast() {
        val moderate = WalkWeightProjection.estimate(80.0, 60, 7, WalkPace.MODERATE, weeks = 12)!!
        val fewer = WalkWeightProjection.estimate(80.0, 60, 3, WalkPace.MODERATE, weeks = 12)!!
        val brisk = WalkWeightProjection.estimate(80.0, 60, 7, WalkPace.BRISK, weeks = 12)!!
        val none = WalkWeightProjection.estimate(80.0, 60, 0, WalkPace.MODERATE, weeks = 12)!!
        assertThat(fewer.lossKg).isLessThan(moderate.lossKg)
        assertThat(brisk.lossKg).isGreaterThan(moderate.lossKg)
        assertThat(none.weightKg).isEqualTo(80.0)
        assertThat(none.lossKg).isEqualTo(0.0)
    }

    @Test
    fun rejectsInvalidPlanInputs() {
        assertThat(WalkWeightProjection.estimate(Double.NaN, 60, 7, WalkPace.MODERATE, weeks = 4)).isNull()
        assertThat(WalkWeightProjection.estimate(80.0, 60, 8, WalkPace.MODERATE, weeks = 4)).isNull()
        assertThat(WalkWeightProjection.estimate(80.0, -1, 7, WalkPace.MODERATE, weeks = 4)).isNull()
    }
}

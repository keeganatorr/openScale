/*
 * openScale
 * Copyright (C) 2025 olie.xdev <olie.xdeveloper@googlemail.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.health.openscale.ui.screen.overview

import android.text.format.DateFormat as AndroidDateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import com.health.openscale.R
import com.health.openscale.core.data.MeasurementType
import com.health.openscale.core.data.UnitType
import com.health.openscale.core.model.AggregatedMeasurement
import com.health.openscale.core.utils.LocaleUtils
import com.health.openscale.ui.components.MeasurementIcon
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date

private val forest = Color(0xFF19392A)
private val deepForest = Color(0xFF102A20)
private val lime = Color(0xFFC8EF9B)
private val pale = Color(0xFFE5F1E3)
private val mutedGreen = Color(0xFFC3D7C4)

@Composable
internal fun TodayHeading() {
    val locale = Locale.current.platformLocale
    val day = LocalDate.now()
    val date = remember(locale, day) {
        val pattern = AndroidDateFormat.getBestDateTimePattern(locale, "EEEEMMMMd")
        SimpleDateFormat(pattern, locale).format(Date())
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(date, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.redesign_today), style = MaterialTheme.typography.headlineLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodaySummary(
    measurements: List<AggregatedMeasurement>,
    aggregated: Boolean,
    onTrends: () -> Unit,
) {
    val latest = measurements.first().enriched
    val context = LocalContext.current
    val locale = Locale.current.platformLocale
    val weight = remember(measurements) {
        measurements.firstNotNullOfOrNull { item ->
            item.enriched.valuesWithTrend.firstOrNull {
                it.currentValue.type.key == MeasurementType.WEIGHT && it.currentValue.type.isEnabled &&
                    it.currentValue.value.floatValue?.isFinite() == true
            }?.let { it to item.enriched.measurementWithValues.measurement.timestamp }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TodayHeading()
        weight?.let { (reading, timestamp) ->
            val type = reading.currentValue.type
            val value = reading.currentValue.value.floatValue!!
            val trend = remember(measurements, type.unit) {
                measurements.asSequence().mapNotNull { item ->
                    item.enriched.valuesWithTrend.firstOrNull { it.currentValue.type.key == MeasurementType.WEIGHT }
                        ?.currentValue?.value?.floatValue?.takeIf { it.isFinite() }?.let {
                            item.enriched.measurementWithValues.measurement.timestamp to it
                        }
                }.take(24).sortedBy { it.first }.toList()
            }
            val date = remember(timestamp, locale) {
                DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(timestamp))
            }
            Surface(shape = MaterialTheme.shapes.extraLarge, color = forest, contentColor = pale) {
                Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(forest, deepForest)))) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            stringResource(if (aggregated) R.string.redesign_period_weight else R.string.redesign_latest_weight),
                            style = MaterialTheme.typography.labelLarge,
                            color = lime,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
                            Text(
                                LocaleUtils.formatValueWithoutUnit(value.toString(), type.unit, locale = locale, fixedDecimals = true),
                                style = MaterialTheme.typography.displayLarge,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (type.unit != UnitType.ST) {
                                Text(type.unit.displayName, Modifier.padding(bottom = 8.dp), color = mutedGreen, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Text(date, style = MaterialTheme.typography.bodySmall, color = mutedGreen)
                        if (trend.size > 1) WeightSparkline(trend, Modifier.fillMaxWidth().height(58.dp).padding(top = 8.dp))
                        TextButton(
                            onClick = onTrends,
                            colors = ButtonDefaults.textButtonColors(contentColor = lime),
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(stringResource(R.string.redesign_view_trends))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.padding(start = 5.dp).size(18.dp))
                        }
                    }
                }
            }
        }
        val metrics = latest.valuesWithTrend
            .filter { it.currentValue.type.key in summaryKeys && it.currentValue.type.isEnabled && it.currentValue.value.floatValue?.isFinite() == true }
            .sortedBy { summaryKeys.indexOf(it.currentValue.type.key) }
            .take(4)
        if (metrics.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 2,
            ) {
                metrics.forEach { entry ->
                    val reading = entry.currentValue
                    Surface(
                        modifier = Modifier.weight(1f).fillMaxRowHeight(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = ButtonDefaults.outlinedButtonBorder(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MeasurementIcon(reading.type.icon.resource, size = 19.dp, tint = MaterialTheme.colorScheme.primary)
                            Text(reading.type.getDisplayName(context), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                LocaleUtils.formatValueForDisplay(reading.value.floatValue.toString(), reading.type.unit, locale = locale),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val summaryKeys = listOf(MeasurementType.BODY_FAT, MeasurementType.MUSCLE, MeasurementType.WATER, MeasurementType.BMI)

@Composable
private fun WeightSparkline(points: List<Pair<Long, Float>>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val low = points.minOf { it.second }
        val amplitude = points.maxOf { it.second } - low
        val timeSpan = (points.last().first - points.first().first).coerceAtLeast(1)
        val inset = 5.dp.toPx()
        val width = (size.width - inset * 2).coerceAtLeast(0f)
        val height = (size.height - inset * 2).coerceAtLeast(0f)
        val positions = points.mapIndexed { index, (time, value) ->
            val x = if (timeSpan > 1) (time - points.first().first) / timeSpan.toFloat() else index / points.lastIndex.toFloat()
            val y = if (amplitude > 0f) (value - low) / amplitude else 0.5f
            Offset(inset + x * width, inset + (1f - y) * height)
        }
        for (fraction in listOf(0.25f, 0.65f, 1f)) {
            val y = size.height * fraction
            drawLine(pale.copy(alpha = 0.13f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        fun trace(path: Path) {
            path.moveTo(positions.first().x, positions.first().y)
            positions.drop(1).forEach { path.lineTo(it.x, it.y) }
        }
        val area = Path().apply {
            trace(this)
            lineTo(positions.last().x, size.height)
            lineTo(positions.first().x, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(lime.copy(alpha = 0.18f), Color.Transparent)))
        drawPath(Path().apply { trace(this) }, lime, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(lime, 4.dp.toPx(), positions.last())
    }
}

@Composable
internal fun DashboardEmpty(
    hasProfile: Boolean,
    onPrimary: () -> Unit,
    onBluetooth: () -> Unit = {},
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            TodayHeading()
            Surface(shape = MaterialTheme.shapes.extraLarge, color = forest, contentColor = pale) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Box(
                        Modifier.fillMaxWidth().height(168.dp)
                            .background(Brush.verticalGradient(listOf(Color(0xFF244936), forest))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.fillMaxSize().clipToBounds()) {
                            for (radius in listOf(43.dp, 65.dp, 86.dp, 109.dp, 133.dp, 158.dp)) {
                                drawCircle(lime.copy(alpha = 0.16f), radius.toPx(), style = Stroke(1.dp.toPx()))
                            }
                        }
                        Box(
                            Modifier.graphicsLayer { rotationZ = -8f }
                                .size(82.dp).background(lime, MaterialTheme.shapes.large),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.MonitorWeight, null, Modifier.size(41.dp), tint = deepForest)
                        }
                    }
                    Column(
                        Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Text(
                            stringResource(if (hasProfile) R.string.redesign_first_measurement else R.string.redesign_tracking_title),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            stringResource(if (hasProfile) R.string.redesign_first_measurement_description else R.string.redesign_tracking_description),
                            color = mutedGreen,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = onPrimary,
                            modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = lime, contentColor = deepForest),
                        ) {
                            Icon(if (hasProfile) Icons.Filled.Add else Icons.Filled.PersonAdd, null, Modifier.padding(end = 8.dp).size(20.dp))
                            Text(stringResource(if (hasProfile) R.string.action_add_measurement else R.string.action_add_user))
                        }
                    }
                }
            }
            if (hasProfile) {
                FilledTonalButton(onClick = onBluetooth, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Bluetooth, null, Modifier.padding(end = 8.dp).size(20.dp))
                    Text(stringResource(R.string.redesign_connect_scale))
                }
            }
        }
    }
}

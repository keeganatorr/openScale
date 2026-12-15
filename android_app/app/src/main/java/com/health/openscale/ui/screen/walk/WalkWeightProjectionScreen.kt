package com.health.openscale.ui.screen.walk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.health.openscale.R
import com.health.openscale.core.data.WalkLog
import com.health.openscale.core.data.WalkPace
import com.health.openscale.core.model.WalkWeightProjection
import com.health.openscale.core.utils.CalculationUtils
import com.health.openscale.ui.shared.SharedViewModel
import java.text.NumberFormat
import java.time.LocalDate
import kotlin.math.roundToInt

private val projectionWeeks = listOf(4, 12, 26, 52)

@Composable
fun WalkWeightProjectionScreen(sharedViewModel: SharedViewModel, viewModel: WalkLogViewModel = hiltViewModel()) {
    val profile by sharedViewModel.selectedUser.collectAsStateWithLifecycle()
    val user = profile
    if (user == null || CalculationUtils.ageOn(System.currentTimeMillis(), user.birthDate) < 18) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(if (user == null) R.string.walk_select_profile else R.string.walk_projection_adults))
        }
        return
    }

    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    val loggedWeightKg by remember(user.id, today) { viewModel.observeWeightKg(user.id, today) }
        .collectAsStateWithLifecycle(initialValue = null)
    val locale = LocalConfiguration.current.locales[0]
    val decimalMarks = remember(locale) { walkWeightDecimalMarks(locale) }
    val formatter = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 } }
    val focus = LocalFocusManager.current
    var walksPerWeek by rememberSaveable(user.id) { mutableIntStateOf(7) }
    var minutesInput by rememberSaveable(user.id) { mutableStateOf(WalkLog.GOAL_MINUTES.toString()) }
    var weightInput by rememberSaveable(user.id) { mutableStateOf("") }
    var pace by rememberSaveable(user.id) { mutableStateOf(WalkPace.MODERATE) }

    val enteredWeight = weightInput.parseWalkWeight(decimalMarks)
    val startingWeightKg = if (weightInput.isBlank()) loggedWeightKg else enteredWeight
    val weightInvalid = weightInput.isNotBlank() && enteredWeight == null
    val minutes = minutesInput.toIntOrNull()?.takeIf { it in 1..WalkLog.MAX_MINUTES }
    val points = if (startingWeightKg == null || minutes == null) emptyList() else projectionWeeks.mapNotNull { weeks ->
        WalkWeightProjection.estimate(startingWeightKg, minutes, walksPerWeek, pace, weeks)
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.walk_projection_intro), style = MaterialTheme.typography.bodyMedium)
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { if (it.length <= 8 && it.all { char -> char.isDigit() || char in decimalMarks }) weightInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.walk_projection_weight)) },
                    placeholder = loggedWeightKg?.let { weight -> { Text(formatter.format(weight)) } },
                    supportingText = {
                        if (weightInvalid) {
                            Text(stringResource(R.string.walk_weight_invalid))
                        } else if (weightInput.isBlank()) {
                            Text(loggedWeightKg?.let { stringResource(R.string.walk_weight_profile, formatter.format(it)) }
                                ?: stringResource(R.string.walk_projection_no_weight))
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    singleLine = true,
                    isError = weightInvalid,
                )
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) minutesInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.walk_projection_minutes)) },
                    supportingText = if (minutesInput.isNotEmpty() && minutes == null) {
                        { Text(stringResource(R.string.walk_minutes_range, WalkLog.MAX_MINUTES)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    singleLine = true,
                    isError = minutesInput.isNotEmpty() && minutes == null,
                )
                WalkPacePicker(pace = pace, onPaceChange = { pace = it })
                val frequencyLabel = stringResource(R.string.walk_projection_frequency, walksPerWeek)
                Text(frequencyLabel, style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = walksPerWeek.toFloat(),
                    onValueChange = { walksPerWeek = it.roundToInt() },
                    valueRange = 0f..7f,
                    steps = 6,
                    modifier = Modifier.semantics { contentDescription = frequencyLabel },
                )
            }
        }
        if (points.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.walk_projection_results), style = MaterialTheme.typography.titleLarge)
                    ProjectionRow(
                        stringResource(R.string.walk_projection_after),
                        stringResource(R.string.walk_projection_loss),
                        stringResource(R.string.walk_projection_body_weight),
                        header = true,
                    )
                    HorizontalDivider()
                    points.forEach { point ->
                        ProjectionRow(
                            stringResource(R.string.walk_projection_weeks, point.weeks),
                            stringResource(R.string.walk_projection_kg, formatter.format(point.lossKg)),
                            stringResource(R.string.walk_projection_kg, formatter.format(point.weightKg)),
                        )
                    }
                }
            }
        }
        Text(stringResource(R.string.walk_projection_assumptions), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProjectionRow(whenLabel: String, lossLabel: String, weightLabel: String, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(whenLabel, Modifier.weight(1f), style = style)
        Text(lossLabel, Modifier.weight(1f), textAlign = TextAlign.End, style = style)
        Text(weightLabel, Modifier.weight(1f), textAlign = TextAlign.End, style = style)
    }
}

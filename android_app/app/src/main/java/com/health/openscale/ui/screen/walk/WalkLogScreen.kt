package com.health.openscale.ui.screen.walk

import android.Manifest
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.health.openscale.R
import com.health.openscale.core.data.WalkLog
import com.health.openscale.core.data.WalkPace
import com.health.openscale.ui.screen.dialog.DeleteConfirmationDialog
import com.health.openscale.ui.shared.SharedViewModel
import java.text.NumberFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun WalkLogScreen(
    sharedViewModel: SharedViewModel,
    onOpenProjection: () -> Unit,
    viewModel: WalkLogViewModel = hiltViewModel(),
) {
    val log by viewModel.log.collectAsStateWithLifecycle()
    val enabled by viewModel.reminderEnabled.collectAsStateWithLifecycle(initialValue = true)
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    var today by remember { mutableStateOf(LocalDate.now()) }

    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        sharedViewModel.setTopBarActions(emptyList())
        onPauseOrDispose {}
    }
    LaunchedEffect(saveFailed) {
        if (saveFailed) sharedViewModel.showSnackbar(messageResId = R.string.walk_error)
    }

    val userId = log?.userId
    if (userId == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            if (log == null) CircularProgressIndicator() else Text(stringResource(R.string.walk_select_profile))
        }
        return
    }

    val entries = log?.entries.orEmpty()
    val epochDay = today.toEpochDay()
    val todayEntry = entries.firstOrNull { it.epochDay == epochDay }
    val minutesToday = todayEntry?.minutes ?: 0
    val recent = remember(entries, epochDay) { entries.filter { it.epochDay in (epochDay - 6)..epochDay } }
    var editingDay by rememberSaveable(userId) { mutableStateOf<Long?>(null) }
    var deletingDay by rememberSaveable(userId) { mutableStateOf<Long?>(null) }
    var pickingDay by rememberSaveable(userId) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedButton(onClick = onOpenProjection, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.walk_projection_title))
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.walk_daily_progress, minutesToday, WalkLog.GOAL_MINUTES),
                        style = MaterialTheme.typography.headlineSmall)
                    LinearProgressIndicator(
                        progress = { (minutesToday.toFloat() / WalkLog.GOAL_MINUTES).coerceAtMost(1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (todayEntry?.minutes == 0) Text(stringResource(R.string.walk_skipped))
                    WalkEntryForm(userId, today, todayEntry, saving, viewModel)
                    if (todayEntry != null) {
                        TextButton(onClick = { deletingDay = epochDay }, enabled = !saving) {
                            Text(stringResource(R.string.delete_button_label))
                        }
                    }
                }
            }
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.walk_recent_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.walk_recent_summary,
                        recent.sumOf { it.minutes }, recent.count { it.minutes >= WalkLog.GOAL_MINUTES }))
                    val walked = recent.filter { it.minutes > 0 }
                    val estimates = walked.mapNotNull { it.activeKilojoules }
                    if (walked.isNotEmpty()) {
                        Text(energyLabel(estimates.takeIf { it.isNotEmpty() }?.sum()))
                        if (estimates.isNotEmpty() && estimates.size < walked.size) {
                            Text(stringResource(R.string.walk_energy_incomplete), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(stringResource(R.string.walk_energy_method), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { WalkReminderSettings(enabled, viewModel::setReminderEnabled, viewModel::refreshReminders) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.walk_history_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { pickingDay = true }) { Text(stringResource(R.string.walk_pick_date)) }
            }
            if (entries.isEmpty()) Text(stringResource(R.string.walk_history_empty))
        }
        items(entries, key = { it.epochDay }) { entry ->
            Card(onClick = { editingDay = entry.epochDay }) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(dateLabel(entry.epochDay), style = MaterialTheme.typography.titleMedium)
                    if (entry.minutes == 0) {
                        Text(stringResource(R.string.walk_skipped))
                    } else {
                        Text(stringResource(R.string.walk_duration_with_pace, entry.minutes, paceLabel(entry.pace)))
                        Text(energyLabel(entry.activeKilojoules), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    if (pickingDay) WalkDatePicker(epochDay, onDismiss = { pickingDay = false }) {
        pickingDay = false
        editingDay = it
    }
    editingDay?.let { day ->
        val entry = entries.firstOrNull { it.epochDay == day }
        AlertDialog(
            onDismissRequest = { editingDay = null },
            title = { Text(dateLabel(day)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WalkEntryForm(userId, LocalDate.ofEpochDay(day), entry, saving, viewModel) { editingDay = null }
                }
            },
            confirmButton = { TextButton(onClick = { editingDay = null }) { Text(stringResource(R.string.cancel_button)) } },
            dismissButton = {
                if (entry != null) {
                    TextButton(onClick = {
                        editingDay = null
                        deletingDay = day
                    }, enabled = !saving) { Text(stringResource(R.string.delete_button_label)) }
                }
            },
        )
    }
    deletingDay?.let { day ->
        DeleteConfirmationDialog(
            onDismissRequest = { deletingDay = null },
            onConfirm = { viewModel.delete(userId, day) { deletingDay = null } },
            title = stringResource(R.string.walk_delete_title),
            text = dateLabel(day),
        )
    }
}

@Composable
private fun WalkEntryForm(
    userId: Int,
    day: LocalDate,
    entry: WalkLog?,
    saving: Boolean,
    viewModel: WalkLogViewModel,
    onSaved: () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    val locale = LocalConfiguration.current.locales[0]
    val decimalMarks = remember(locale) { walkWeightDecimalMarks(locale) }
    val weightFormatter = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    val profileWeight by remember(userId, day) { viewModel.observeWeightKg(userId, day) }
        .collectAsStateWithLifecycle(initialValue = null)
    val defaultWeight = entry?.estimateWeightKg ?: profileWeight
    var input by rememberSaveable(userId, day.toEpochDay(), entry?.minutes) {
        mutableStateOf(entry?.minutes?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var pace by rememberSaveable(userId, day.toEpochDay(), entry?.pace) {
        mutableStateOf(entry?.pace ?: WalkPace.MODERATE)
    }
    var weightInput by rememberSaveable(userId, day.toEpochDay(), entry?.estimateWeightKg) { mutableStateOf("") }
    val minutes = input.toIntOrNull()?.takeIf { it in 1..WalkLog.MAX_MINUTES }
    val enteredWeight = weightInput.parseWalkWeight(decimalMarks)
    val invalidWeight = weightInput.isNotEmpty() && enteredWeight == null
    val weightKg = if (invalidWeight) null else enteredWeight ?: defaultWeight
    val energy = minutes?.let { WalkLog.estimateActiveKilojoules(it, weightKg, pace) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) input = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.walk_minutes_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            enabled = !saving,
            singleLine = true,
            isError = input.isNotEmpty() && minutes == null,
            supportingText = if (input.isNotEmpty() && minutes == null) {
                { Text(stringResource(R.string.walk_minutes_range, WalkLog.MAX_MINUTES)) }
            } else null,
        )
        WalkPacePicker(pace = pace, onPaceChange = { pace = it }, enabled = !saving)
        OutlinedTextField(
            value = weightInput,
            onValueChange = { if (it.length <= 8 && it.all { char -> char.isDigit() || char in decimalMarks }) weightInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.walk_weight_label)) },
            placeholder = defaultWeight?.let { weight -> { Text(weightFormatter.format(weight)) } },
            supportingText = {
                val weightLabel = when {
                    invalidWeight -> stringResource(R.string.walk_weight_invalid)
                    entry?.estimateWeightKg != null -> stringResource(R.string.walk_weight_saved, weightFormatter.format(entry.estimateWeightKg))
                    defaultWeight != null -> stringResource(R.string.walk_weight_profile, weightFormatter.format(defaultWeight))
                    else -> stringResource(R.string.walk_weight_optional)
                }
                Text(weightLabel)
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            enabled = !saving,
            singleLine = true,
            isError = invalidWeight,
        )
        if (minutes != null && !invalidWeight) {
            Text(
                if (energy == null) stringResource(R.string.walk_estimate_add_weight) else energyLabel(energy),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                focus.clearFocus()
                if (minutes != null) viewModel.save(userId, day, minutes, pace, weightKg, onSaved)
            }, enabled = !saving && minutes != null && !invalidWeight) {
                Text(stringResource(R.string.walk_save))
            }
            TextButton(onClick = {
                focus.clearFocus()
                viewModel.save(userId, day, 0, WalkPace.MODERATE, null, onSaved)
            }, enabled = !saving) {
                Text(stringResource(R.string.walk_skip))
            }
        }
    }
}

@Composable
internal fun WalkPacePicker(pace: WalkPace, onPaceChange: (WalkPace) -> Unit, enabled: Boolean = true) {
    Column {
        Text(stringResource(R.string.walk_pace_label), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WalkPace.entries.forEach { option ->
                FilterChip(
                    selected = pace == option,
                    onClick = { onPaceChange(option) },
                    label = { Text(paceLabel(option)) },
                    enabled = enabled,
                )
            }
        }
        val paceRange = when (pace) {
            WalkPace.SLOW -> R.string.walk_pace_slow_range
            WalkPace.MODERATE -> R.string.walk_pace_moderate_range
            WalkPace.BRISK -> R.string.walk_pace_brisk_range
        }
        Text(stringResource(paceRange), style = MaterialTheme.typography.bodySmall)
    }
}

internal fun walkWeightDecimalMarks(locale: java.util.Locale): Set<Char> =
    setOf('.', ',', DecimalFormatSymbols.getInstance(locale).decimalSeparator)

internal fun String.parseWalkWeight(decimalMarks: Set<Char>): Double? = map { char ->
    if (char in decimalMarks) '.' else char.digitToIntOrNull()?.digitToChar() ?: char
}.joinToString("").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

@Composable
private fun paceLabel(pace: WalkPace) = stringResource(when (pace) {
    WalkPace.SLOW -> R.string.walk_pace_slow
    WalkPace.MODERATE -> R.string.walk_pace_moderate
    WalkPace.BRISK -> R.string.walk_pace_brisk
})

@Composable
private fun WalkReminderSettings(enabled: Boolean, onEnabled: (Boolean) -> Unit, onResume: () -> Unit) {
    val context = LocalContext.current
    val alarms = remember(context) { context.getSystemService(AlarmManager::class.java) }
    var permitNotifications by remember { mutableStateOf(false) }
    var permitExactAlarms by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        permitNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        permitExactAlarms = alarms.canScheduleExactAlarms()
        onResume()
        onPauseOrDispose {}
    }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permitNotifications = granted
        if (granted) onResume()
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = onEnabled),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.walk_reminder_setting), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.walk_reminder_time), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = null)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && enabled && !permitNotifications) {
                TextButton(onClick = { requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(stringResource(R.string.reminder_allow_notifications))
                }
            }
            if (enabled && !permitExactAlarms) {
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                    } catch (_: ActivityNotFoundException) {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                    }
                }) { Text(stringResource(R.string.reminder_allow_exact_time)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalkDatePicker(today: Long, onDismiss: () -> Unit, onSelect: (Long) -> Unit) {
    val millisPerDay = 86_400_000L // Material's date picker encodes calendar dates in UTC.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (today - 1) * millisPerDay,
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis < today * millisPerDay
                override fun isSelectableYear(year: Int) = year <= LocalDate.ofEpochDay(today).year
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onSelect(Math.floorDiv(it, millisPerDay)) } }) {
                Text(stringResource(R.string.dialog_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel_button)) } },
    ) { DatePicker(state) }
}

@Composable
private fun energyLabel(energy: Double?) = if (energy == null) {
    stringResource(R.string.walk_energy_unavailable)
} else {
    val formatter = remember { NumberFormat.getIntegerInstance() }
    stringResource(R.string.walk_energy_value, formatter.format(energy))
}

private fun dateLabel(day: Long): String = LocalDate.ofEpochDay(day)
    .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

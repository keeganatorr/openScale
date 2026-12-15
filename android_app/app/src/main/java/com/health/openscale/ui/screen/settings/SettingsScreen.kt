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
package com.health.openscale.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.health.openscale.R
import com.health.openscale.core.update.AppUpdates
import com.health.openscale.ui.navigation.Routes
import com.health.openscale.ui.shared.SharedViewModel

private data class Setting(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val icon: ImageVector,
    val route: String,
)

private val personalize = listOf(
    Setting(R.string.settings_item_general, R.string.redesign_settings_general_hint, Icons.Filled.Tune, Routes.GENERAL_SETTINGS),
    Setting(R.string.settings_item_user, R.string.redesign_settings_users_hint, Icons.Filled.Person, Routes.USER_SETTINGS),
    Setting(R.string.settings_item_measurement_types, R.string.redesign_settings_types_hint, Icons.Filled.Edit, Routes.MEASUREMENT_TYPES),
    Setting(R.string.settings_item_chart, R.string.redesign_settings_chart_hint, Icons.AutoMirrored.Filled.ShowChart, Routes.CHART_SETTINGS),
)

private val devicesAndData = listOf(
    Setting(R.string.settings_item_bluetooth, R.string.redesign_settings_bluetooth_hint, Icons.Filled.Bluetooth, Routes.BLUETOOTH_SETTINGS),
    Setting(R.string.settings_item_data_management, R.string.redesign_settings_data_hint, Icons.Filled.Storage, Routes.DATA_MANAGEMENT_SETTINGS),
    Setting(R.string.settings_item_about, R.string.redesign_settings_about_hint, Icons.Filled.Info, Routes.ABOUT_SETTINGS),
)

private val updates = Setting(R.string.app_updates_title, R.string.app_updates_summary, Icons.Filled.SystemUpdate, Routes.APP_UPDATES)

@Composable
fun SettingsScreen(
    navController: NavController,
    sharedViewModel: SharedViewModel,
    selectedRoute: String? = null,
    onOpenItem: ((String) -> Unit)? = null,
) {
    val title = stringResource(R.string.route_title_settings)
    if (selectedRoute == null) {
        LaunchedEffect(title) {
            sharedViewModel.setTopBarTitle(title)
            sharedViewModel.setTopBarActions(emptyList())
        }
    }

    val open = onOpenItem ?: { route -> navController.navigate(route) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 680.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val items = if (AppUpdates.supported) listOf(updates) + devicesAndData else devicesAndData
            SettingsSection(R.string.redesign_devices_and_data, items, selectedRoute, open)
            SettingsSection(R.string.redesign_personalize, personalize, selectedRoute, open)
        }
    }
}

@Composable
private fun SettingsSection(
    @StringRes heading: Int,
    items: List<Setting>,
    selectedRoute: String?,
    onOpen: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(heading),
            Modifier.padding(start = 3.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurfaceVariant,
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surface,
            border = BorderStroke(1.dp, scheme.outlineVariant),
        ) {
            Column {
                items.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(Modifier.padding(start = 65.dp, end = 16.dp))
                    Surface(
                        onClick = { onOpen(item.route) },
                        color = if (item.route == selectedRoute) scheme.primaryContainer else scheme.surface,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).background(scheme.surfaceContainerHigh, MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(item.icon, null, Modifier.size(20.dp), tint = scheme.primary)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(item.description), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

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
package com.health.openscale.ui.navigation

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowSizeClass
import com.health.openscale.R
import com.health.openscale.core.data.IconResource
import com.health.openscale.core.data.User
import com.health.openscale.ui.navigation.Routes.getIconForRoute
import com.health.openscale.ui.screen.dialog.AssistedWeighingDialog
import com.health.openscale.ui.screen.dialog.BluetoothUserInteractionDialog
import com.health.openscale.ui.screen.settings.BluetoothViewModel
import com.health.openscale.ui.screen.settings.SettingsViewModel
import com.health.openscale.ui.shared.SharedViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.time.Duration.Companion.milliseconds

/**
 * Main composable function that sets up the application's navigation structure.
 * This includes adaptive navigation, a top bar, a snackbar host for displaying
 * messages, and a [NavHost] for handling screen transitions based on defined routes.
 *
 * It observes [SharedViewModel] for shared UI state like the top bar title, actions,
 * user information, and snackbar messages.
 *
 * @param sharedViewModel The [SharedViewModel] instance shared across multiple screens,
 *                        providing access to shared data and UI event channels.
 */
@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun AppNavigation(sharedViewModel: SharedViewModel, notificationRoute: String?, onNotificationOpened: () -> Unit) {
    val resources = LocalResources.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Initialize ViewModels that might be needed by screens within this navigation structure
    val settingsViewModel: SettingsViewModel = hiltViewModel()

    val bluetoothViewModel: BluetoothViewModel = hiltViewModel()

    // Observe the current navigation route
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route

    LaunchedEffect(notificationRoute, currentRoute) {
        if (notificationRoute != null && currentRoute != null) {
            navController.navigate(notificationRoute) { launchSingleTop = true }
            onNotificationOpened()
        }
    }

    val mainRoutes = listOf(
        Routes.OVERVIEW,
        Routes.GRAPH,
        Routes.TABLE,
        Routes.STATISTICS,
        Routes.INSIGHTS,
        Routes.SETTINGS
    )

    // Collect UI states from SharedViewModel
    val topBarTitleFromVM by sharedViewModel.topBarTitle.collectAsState()
    val topBarActions by sharedViewModel.topBarActions.collectAsState()
    val isInContextualSelectionMode by sharedViewModel.isInContextualSelectionMode.collectAsState()
    val allUsers by sharedViewModel.allUsers.collectAsState()
    val selectedUser by sharedViewModel.selectedUser.collectAsState()

    // Resolve the title for the TopAppBar.
    // The title can be provided as a direct String or as a @StringRes Int.
    val topBarTitle = when (val titleData = topBarTitleFromVM) {
        is String -> titleData
        is Int -> if (titleData != Routes.NO_TITLE_RESOURCE_ID) stringResource(id = titleData) else ""
        else -> "" // Default to empty string if title data is null or unexpected type
    }

    // From medium width on (tablets, unfolded foldables, phones in landscape) a navigation rail
    // replaces the modal drawer.
    val useNavigationRail = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

    // The main destination whose back stack is showing, also on its sub-pages (e.g. Settings
    // while editing a user), so the navigation can keep that section selected.
    // Only the start destination and at most one other main destination are on the back stack.
    val activeMainRoute = remember(currentBackStackEntry) {
        mainRoutes.lastOrNull { route ->
            runCatching { navController.getBackStackEntry(route) }.isSuccess
        }
    }

    val navigateToMainRoute: (String) -> Unit = { route ->
        // Tapping the destination that is already active returns to its start page.
        if (route == activeMainRoute) {
            navController.popBackStack(route, inclusive = false)
        } else {
            navController.navigate(route) {
                // Pop up to the start destination of the graph to avoid building up a large back stack.
                popUpTo(navController.graph.startDestinationId) {
                    saveState = true // Save the state of popped destinations.
                }
                // Avoid multiple copies of the same destination when reselecting the same item.
                launchSingleTop = true
                // Restore state when reselecting a previously visited item.
                restoreState = true
            }
        }
    }

    LaunchedEffect(snackbarHostState, sharedViewModel, settingsViewModel, bluetoothViewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            kotlinx.coroutines.flow.merge(
                sharedViewModel.snackbarEvents,
                settingsViewModel.snackbarEvents,
                bluetoothViewModel.snackbarEvents
            )
            .distinctUntilChanged { a, b ->
                    a.messageResId == b.messageResId && a.message == b.message && a.messageFormatArgs == b.messageFormatArgs
            }
            .debounce(150.milliseconds)
            .collect { evt ->
                val msg = evt.message ?: resources.getString(
                    requireNotNull(evt.messageResId),
                    *evt.messageFormatArgs.toTypedArray()
                )
                val action = evt.actionLabel ?: evt.actionLabelResId?.let { resources.getString(it) }
                val res = snackbarHostState.run {
                    currentSnackbarData?.dismiss()
                    showSnackbar(
                        message = msg,
                        actionLabel = action,
                        duration = evt.duration
                    )
                }
                if (res == SnackbarResult.ActionPerformed) evt.onAction?.invoke()
            }
        }
    }

    // --- Global dialogs shown above the navigation host ---
    AssistedWeighingDialog(
        sharedViewModel = sharedViewModel,
        bluetoothViewModel = bluetoothViewModel,
        allUsers = allUsers
    )

    BluetoothUserInteractionDialog(
        bluetoothViewModel = bluetoothViewModel,
        sharedViewModel = sharedViewModel
    )

    val activeSection = when (activeMainRoute) {
        in trendRoutes -> Routes.GRAPH
        else -> activeMainRoute
    }
    val isMain = currentRoute == null || currentRoute in mainRoutes
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (useNavigationRail) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface,
                header = { ScaleMark(Modifier.padding(top = 12.dp, bottom = 8.dp)) },
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    sections.forEach { section ->
                        NavigationRailItem(
                            selected = activeSection == section.route,
                            onClick = { navigateToMainRoute(section.route) },
                            icon = { Icon(getIconForRoute(section.route), null) },
                            label = { Text(stringResource(section.label)) },
                        )
                    }
                }
            }
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Scaffold(
            modifier = Modifier.weight(1f),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail && isMain && !isInContextualSelectionMode) {
                    AppTabs(activeSection, navigateToMainRoute)
                }
            },
            topBar = {
                val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                            .padding(start = if (isMain) 20.dp else 8.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isMain) {
                            IconButton(onClick = {
                                if (backDispatcher != null) backDispatcher.onBackPressed()
                                else navController.popBackStack()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.content_desc_back))
                            }
                        }
                        if (currentRoute == Routes.OVERVIEW && !useNavigationRail) {
                            ScaleMark()
                            Spacer(Modifier.width(10.dp))
                        }
                        val title = when {
                            currentRoute == Routes.WALK_LOG -> stringResource(R.string.walk_log_title)
                            currentRoute == Routes.WALK_WEIGHT_PROJECTION -> stringResource(R.string.walk_projection_title)
                            currentRoute == Routes.APP_UPDATES -> stringResource(R.string.app_updates_title)
                            isInContextualSelectionMode -> topBarTitle
                            currentRoute in trendRoutes -> stringResource(R.string.redesign_trends)
                            currentRoute == Routes.TABLE -> stringResource(R.string.redesign_history)
                            currentRoute == Routes.OVERVIEW -> stringResource(R.string.app_name)
                            else -> topBarTitle
                        }
                        Text(
                            text = title,
                            modifier = Modifier.weight(1f),
                            style = if (isMain) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val visibleTopBarActions = when (currentRoute) {
                            Routes.WALK_LOG, Routes.WALK_WEIGHT_PROJECTION, Routes.APP_UPDATES -> emptyList()
                            else -> topBarActions
                        }
                        visibleTopBarActions.forEach { action ->
                            Box {
                                val description = action.contentDescriptionResId?.let { stringResource(it) }
                                    ?: action.contentDescription
                                if (action.contentDescriptionResId == R.string.action_save_measurement) {
                                    Button(onClick = action.onClick, modifier = Modifier.padding(start = 4.dp)) {
                                        Text(stringResource(R.string.redesign_save), Modifier.semantics {
                                            contentDescription = description.orEmpty()
                                        })
                                    }
                                } else {
                                    IconButton(onClick = action.onClick) {
                                        Icon(action.icon, description, tint = action.tint ?: LocalContentColor.current)
                                    }
                                }
                                action.dropdownContent?.invoke()
                            }
                        }
                        if (!isInContextualSelectionMode && isMain && allUsers.isNotEmpty() && currentRoute != Routes.SETTINGS) {
                            UserDropdownAsAction(
                                users = allUsers,
                                selectedUser = selectedUser,
                                onUserSelected = sharedViewModel::selectUser,
                                onManageUsersClicked = { navController.navigate(Routes.USER_SETTINGS) },
                            )
                        }
                    }
                    if (currentRoute in trendRoutes) {
                        TrendTabs(currentRoute, navigateToMainRoute)
                    }
                }
            }
        ) { innerPadding ->
            AppNavHost(navController, innerPadding, sharedViewModel, settingsViewModel, bluetoothViewModel)
        }
    }
}

private data class Section(val route: String, @StringRes val label: Int)

private val sections = listOf(
    Section(Routes.OVERVIEW, R.string.redesign_today),
    Section(Routes.GRAPH, R.string.redesign_trends),
    Section(Routes.TABLE, R.string.redesign_history),
    Section(Routes.SETTINGS, R.string.route_title_settings),
)

private val trendSections = listOf(
    Section(Routes.GRAPH, R.string.route_title_graph),
    Section(Routes.STATISTICS, R.string.route_title_statistics),
    Section(Routes.INSIGHTS, R.string.route_title_insights),
)

private val trendRoutes = trendSections.map { it.route }

@Composable
private fun ScaleMark(modifier: Modifier = Modifier) {
    Box(
        modifier.size(36.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.ShowChart, null, Modifier.size(21.dp), MaterialTheme.colorScheme.onPrimary)
    }
}

@Composable
private fun AppTabs(active: String?, navigate: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                sections.forEach { section ->
                    val selected = section.route == active
                    val accent = MaterialTheme.colorScheme.primary
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .selectable(selected, role = Role.Tab, onClick = { navigate(section.route) })
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            Modifier.size(width = 48.dp, height = 28.dp)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(getIconForRoute(section.route), null, Modifier.size(20.dp), if (selected) accent else muted)
                        }
                        Text(
                            stringResource(section.label),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) accent else muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendTabs(route: String?, navigate: (String) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
    ) {
        trendSections.forEachIndexed { index, section ->
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index, trendSections.size),
                onClick = { navigate(section.route) },
                selected = route == section.route,
                label = {
                    Text(stringResource(section.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
            )
        }
    }
}

/**
 * Composable function for a dropdown menu in the TopAppBar to switch users or navigate to user management.
 * This provides a dedicated UI element for user selection and management access.
 *
 * @param users List of available [User]s to display in the dropdown.
 * @param selectedUser The currently selected [User], or null if no user is selected.
 *                     This is used to highlight the current user in the list.
 * @param onUserSelected Callback invoked with the user's ID when a user is selected from the dropdown.
 * @param onManageUsersClicked Callback invoked when the "Manage Users" option is clicked,
 *                             typically to navigate to a user management screen.
 * @param modifier Optional [Modifier] for this composable, allowing for custom styling or layout.
 */
@Composable
fun UserDropdownAsAction(
    users: List<User>,
    selectedUser: User?,
    onUserSelected: (Int) -> Unit,
    onManageUsersClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) } // State to control dropdown visibility.

    if (users.isEmpty()) {
        return // Do not show the dropdown if there are no users.
    }

    val profileDescription = selectedUser?.name ?: stringResource(R.string.manage_users)
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.padding(start = 2.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                .semantics { contentDescription = profileDescription },
        ) {
            val iconResource = selectedUser?.icon?.resource ?: IconResource.VectorResource(Icons.Filled.AccountCircle)

            when (iconResource) {
                is IconResource.VectorResource -> {
                    Icon(
                        imageVector = iconResource.imageVector,
                        contentDescription = null
                    )
                }
                is IconResource.PainterResource -> {
                    Image(
                        painter = painterResource(id = iconResource.id),
                        contentDescription = null
                    )
                }
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false } // Close dropdown when clicked outside.
        ) {
            users.forEach { user ->
                DropdownMenuItem(
                    text = { Text(user.name) },
                    onClick = {
                        onUserSelected(user.id)
                        expanded = false // Close dropdown after selection.
                    },
                    leadingIcon = { // Show a checkmark next to the currently selected user.
                        if (user.id == selectedUser?.id) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.content_desc_selected_user_indicator)
                            )
                        }
                    }
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) // Visual separator.
            DropdownMenuItem(
                text = { Text(stringResource(R.string.manage_users)) },
                onClick = {
                    onManageUsersClicked()
                    expanded = false // Close dropdown after selection.
                },
                leadingIcon = { // Icon for the "Manage Users" option.
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null // Decorative icon, as text already describes the action.
                    )
                }
            )
        }
    }
}

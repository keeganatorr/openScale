package com.health.openscale.ui.screen.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.health.openscale.BuildConfig
import com.health.openscale.R
import com.health.openscale.core.update.AppUpdates
import com.health.openscale.core.update.UpdateProblem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
internal class AppUpdatesViewModel @Inject constructor(private val updates: AppUpdates) : ViewModel() {
    val state = updates.state
    val automatic = updates.automatic

    fun check(manual: Boolean) {
        viewModelScope.launch { updates.check(manual) }
    }

    fun setAutomatic(enabled: Boolean) {
        updates.setAutomatic(enabled)
        if (enabled) check(manual = true)
    }

    suspend fun prepareInstall() = updates.prepareInstall()

    fun installerUnavailable() = updates.installerUnavailable()
}

@Composable
internal fun AppUpdatesScreen(viewModel: AppUpdatesViewModel = hiltViewModel()) {
    if (!AppUpdates.supported) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val automatic by viewModel.automatic.collectAsStateWithLifecycle()
    var canInstall by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    var canNotify by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        canInstall = context.packageManager.canRequestPackageInstalls()
        canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose {}
    }
    LaunchedEffect(viewModel) { viewModel.check(manual = false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted
        if (granted && automatic) viewModel.check(manual = true)
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 650.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.app_updates_installed_build, BuildConfig.VERSION_CODE),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    val candidate = state.candidate
                    val progress = state.downloadPercent
                    when {
                        progress != null -> {
                            Text(stringResource(R.string.app_updates_downloading, progress))
                            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        }
                        state.checking -> {
                            Text(stringResource(R.string.app_updates_checking))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        candidate != null -> {
                            Text(stringResource(
                                if (state.downloaded) R.string.app_updates_ready_build else R.string.app_updates_available_build,
                                candidate.version,
                            ))
                        }
                        state.checked && state.problem == null -> Text(stringResource(R.string.app_updates_current))
                    }
                    val problem = when (state.problem) {
                        UpdateProblem.CONNECTION -> R.string.app_updates_connection_error
                        UpdateProblem.VERIFICATION -> R.string.app_updates_verification_error
                        UpdateProblem.INSTALLER -> R.string.app_updates_installer_error
                        null -> null
                    }
                    if (problem != null) Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
                    if (state.downloaded && !canInstall) {
                        Text(stringResource(R.string.app_updates_install_permission), style = MaterialTheme.typography.bodySmall)
                    }
                    if (candidate != null) {
                        Button(
                            enabled = !state.busy,
                            onClick = {
                                scope.launch {
                                    val nextStep = viewModel.prepareInstall() ?: return@launch
                                    try {
                                        context.startActivity(nextStep)
                                    } catch (_: ActivityNotFoundException) {
                                        viewModel.installerUnavailable()
                                    } catch (_: SecurityException) {
                                        viewModel.installerUnavailable()
                                    }
                                }
                            },
                        ) {
                            Text(stringResource(when {
                                !state.downloaded -> R.string.app_updates_download_install
                                !canInstall -> R.string.app_updates_allow_installs
                                else -> R.string.app_updates_install
                            }))
                        }
                    }
                    OutlinedButton(onClick = { viewModel.check(manual = true) }, enabled = !state.busy) {
                        Text(stringResource(R.string.app_updates_check))
                    }
                }
            }
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().toggleable(automatic, role = Role.Switch, onValueChange = viewModel::setAutomatic),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.app_updates_automatic), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.app_updates_automatic_hint), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = automatic, onCheckedChange = null)
                    }
                    if (automatic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canNotify) {
                        TextButton(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text(stringResource(R.string.app_updates_allow_notifications))
                        }
                    }
                }
            }
        }
    }
}

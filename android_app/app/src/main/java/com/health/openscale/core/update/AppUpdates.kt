package com.health.openscale.core.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.health.openscale.BuildConfig
import com.health.openscale.MainActivity
import com.health.openscale.R
import com.health.openscale.core.utils.LogManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class UpdateProblem { CONNECTION, VERIFICATION, INSTALLER }

internal data class AppUpdateState(
    val candidate: AppUpdateManifest? = null,
    val downloaded: Boolean = false,
    val checked: Boolean = false,
    val checking: Boolean = false,
    val downloadPercent: Int? = null,
    val problem: UpdateProblem? = null,
) {
    val busy get() = checking || downloadPercent != null
}

@Singleton
internal class AppUpdates @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val prefs = context.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val client = AppUpdateClient(context)
    private val lock = Mutex()
    private var lastAutomaticCheck: Long? = null
    private val _automatic = MutableStateFlow(prefs.getBoolean("automatic", true))
    val automatic = _automatic.asStateFlow()
    private val _state = MutableStateFlow(AppUpdateState())
    val state = _state.asStateFlow()

    fun schedule() {
        if (!supported) return
        val manager = WorkManager.getInstance(context)
        if (_automatic.value) {
            val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(1, TimeUnit.HOURS)
                .build()
            manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            manager.cancelUniqueWork(WORK_NAME)
        }
    }

    fun setAutomatic(enabled: Boolean) {
        _automatic.value = enabled
        prefs.edit().putBoolean("automatic", enabled).apply()
        schedule()
        if (!enabled) NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    suspend fun check(manual: Boolean = false) = withContext(Dispatchers.IO) {
        if (!supported) return@withContext
        lock.withLock {
            if (!manual && !_automatic.value) {
                if (_state.value.candidate == null) {
                    cachedUpdate()?.let { _state.value = AppUpdateState(candidate = it, downloaded = true) }
                }
                return@withLock
            }
            val now = SystemClock.elapsedRealtime()
            if (!manual && lastAutomaticCheck?.let { now - it < CHECK_INTERVAL_MS } == true) return@withLock
            lastAutomaticCheck = now
            val cached = cachedUpdate()
            _state.update { current ->
                val candidate = current.candidate ?: cached
                current.copy(candidate = candidate, downloaded = candidate != null && candidate == cached, checking = true, problem = null)
            }
            try {
                val served = client.fetchManifest()
                val candidate = served.takeIf { it.version > BuildConfig.VERSION_CODE }
                _state.value = AppUpdateState(candidate = candidate, checked = true, downloaded = candidate != null && candidate == cached)
                if (candidate != null && _automatic.value) notifyOnce(candidate.version)
                if (candidate == null) NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            } catch (failure: IOException) {
                report(failure)
            } finally {
                _state.update { it.copy(checking = false) }
            }
        }
    }

    /** Downloads a newer signed build as needed and returns Android's next confirmation step. */
    suspend fun prepareInstall(): Intent? = withContext(Dispatchers.IO) {
        if (!supported) return@withContext null
        lock.withLock {
            val candidate = _state.value.candidate ?: return@withLock null
            try {
                if (cachedUpdate() == candidate) {
                    _state.update { it.copy(downloadPercent = 100, problem = null) }
                    try {
                        client.verifyCached(candidate)
                    } catch (failure: InvalidAppUpdate) {
                        forgetDownload()
                        throw failure
                    }
                } else {
                    _state.update { it.copy(downloadPercent = 0, problem = null) }
                    client.download(candidate) { percent -> _state.update { it.copy(downloadPercent = percent) } }
                    prefs.edit().putString("download", candidate.encode(context.packageName)).apply()
                }
                _state.update { it.copy(downloaded = true) }
                if (!context.packageManager.canRequestPackageInstalls()) {
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
                } else {
                    val apk = FileProvider.getUriForFile(context, "${context.packageName}.file_provider", client.cachedApk)
                    Intent(Intent.ACTION_VIEW).setDataAndType(apk, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } catch (failure: IOException) {
                report(failure)
                null
            } catch (failure: PackageManager.NameNotFoundException) {
                LogManager.w("AppUpdates", "Installed package unavailable for update verification")
                _state.update { it.copy(problem = UpdateProblem.VERIFICATION) }
                null
            } finally {
                _state.update { it.copy(downloadPercent = null) }
            }
        }
    }

    fun installerUnavailable() {
        _state.update { it.copy(problem = UpdateProblem.INSTALLER) }
    }

    private fun cachedUpdate(): AppUpdateManifest? {
        val encoded = prefs.getString("download", null) ?: return null
        val candidate = try {
            AppUpdateManifest.decode(encoded, context.packageName)
        } catch (_: InvalidAppUpdate) {
            null
        }
        if (candidate == null || candidate.version <= BuildConfig.VERSION_CODE || client.cachedApk.length() != candidate.size) {
            forgetDownload()
            return null
        }
        return candidate
    }

    private fun forgetDownload() {
        client.cachedApk.delete()
        prefs.edit().remove("download").apply()
        _state.update { it.copy(downloaded = false) }
    }

    private fun report(failure: IOException) {
        LogManager.w("AppUpdates", failure.message ?: "Update request failed")
        _state.update { it.copy(problem = if (failure is InvalidAppUpdate) UpdateProblem.VERIFICATION else UpdateProblem.CONNECTION) }
    }

    private fun notifyOnce(version: Long) {
        if (version <= prefs.getLong("notified", 0L) || !_automatic.value) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.app_updates_title), NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(null, null)
        channel.enableVibration(false)
        notifications.createNotificationChannel(channel)
        val openUpdates = Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_UPDATES)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, NOTIFICATION_ID, openUpdates, PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_foreground)
            .setContentTitle(context.getString(R.string.app_updates_notification))
            .setContentText(context.getString(R.string.app_updates_available_build, version))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setGroup(CHANNEL_ID)
            .build()
        notifications.notify(NOTIFICATION_ID, notification)
        prefs.edit().putLong("notified", version).apply()
    }

    companion object {
        val supported = BuildConfig.BUILD_TYPE == "debug"
        private const val WORK_NAME = "openscale_tailnet_update_check"
        private const val CHECK_INTERVAL_MS = 5 * 60 * 1000L
        private const val CHANNEL_ID = "app_updates"
        private const val NOTIFICATION_ID = 1003
    }
}

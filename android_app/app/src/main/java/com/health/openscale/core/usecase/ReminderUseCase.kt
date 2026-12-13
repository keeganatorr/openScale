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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.health.openscale.core.usecase

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import com.health.openscale.MainActivity
import com.health.openscale.R
import com.health.openscale.core.database.DatabaseRepository
import com.health.openscale.core.facade.SettingsFacade
import com.health.openscale.core.worker.ReminderReceiver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemUTC()
}

@Singleton
class ReminderUseCase @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsFacade,
    private val repository: DatabaseRepository,
    private val clock: Clock,
) {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = NotificationManagerCompat.from(context)
    private val lock = Mutex()
    private val today = MutableStateFlow(dayBounds(now()))

    private val configuration = combine(
        settings.reminderEnabled, settings.reminderDays, settings.reminderHour,
        settings.reminderMinute, settings.reminderText,
    ) { enabled, days, hour, minute, text ->
        Configuration(enabled, days, LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)), text)
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(scope: CoroutineScope) {
        // Retire persisted jobs from builds that used WorkManager for the clock schedule.
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        scope.launch {
            configuration.collect { rescheduleNext() }
        }
        scope.launch {
            combine(today, settings.currentUserId) { bounds, userId -> bounds to userId }
                .flatMapLatest { (bounds, userId) ->
                    if (userId == null) flowOf(false) else repository.observeHasReading(userId, bounds.start, bounds.end)
                }
                .collect { lock.withLock { refreshNotification(now(), configuration.first()) } }
        }
    }

    /** Reconcile after a clock alarm, configuration change, or device restart. */
    suspend fun rescheduleNext() = lock.withLock {
        val now = now()
        today.value = dayBounds(now)
        val config = configuration.first()
        if (config.enabled && config.days.isNotEmpty()) {
            val next = computeNext(now.plusNanos(1), config.days, config.time.hour, config.time.minute)
            scheduleAt(next)
        } else {
            alarms.cancel(alarmIntent())
        }
        refreshNotification(now, config)
    }

    private suspend fun refreshNotification(now: ZonedDateTime, config: Configuration) {
        val due = config.enabled && now.dayOfWeek.name in config.days &&
            !now.toInstant().isBefore(now.toLocalDate().atTime(config.time).atZone(now.zone).toInstant())
        if (!due || !isReminderNeeded(now)) {
            notifications.cancel(NOTIFICATION_ID)
        } else {
            showNotification(config.text, dayBounds(now).end - now.toInstant().toEpochMilli())
        }
    }

    /** A numeric reading anywhere in the current local day clears the reminder. */
    internal suspend fun isReminderNeeded(now: ZonedDateTime = now()): Boolean {
        if (!settings.reminderEnabled.first()) return false
        val userId = settings.currentUserId.first() ?: return false
        val bounds = dayBounds(now)
        return !repository.observeHasReading(userId, bounds.start, bounds.end).first()
    }

    private fun now(): ZonedDateTime = clock.instant().atZone(ZoneId.systemDefault())

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, NOTIFICATION_ID, Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMINDER),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun scheduleAt(next: ZonedDateTime) {
        val trigger = next.toInstant().toEpochMilli()
        val pending = alarmIntent()
        if (alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                return
            } catch (_: SecurityException) {
                // The user can revoke exact alarm access between the check and the call.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
    }

    private fun showNotification(customText: String, untilMidnight: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java)
        val legacyChannel = manager.getNotificationChannel(LEGACY_CHANNEL_ID)
        if (legacyChannel?.importance == NotificationManager.IMPORTANCE_NONE) return

        // Android retains channel importance across updates, so use a new ID for the shade entry.
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
        if (legacyChannel != null) manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        val openApp = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val content = customText.ifBlank { context.getString(R.string.reminder_missing_reading_body) }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_foreground)
            .setContentTitle(context.getString(R.string.reminder_missing_reading_title))
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(untilMidnight)
            .build()
        notifications.notify(NOTIFICATION_ID, notification)
    }

    private data class Configuration(val enabled: Boolean, val days: Set<String>, val time: LocalTime, val text: String)
    private data class DayBounds(val start: Long, val end: Long)

    companion object {
        internal const val WORK_NAME = "daily_reminder_work"
        internal const val CHANNEL_ID = "daily_measurement_reminder"
        internal const val LEGACY_CHANNEL_ID = "silent_measurement_reminder"
        internal const val NOTIFICATION_ID = 1001
        internal const val ACTION_REMINDER = "com.health.openscale.action.CHECK_DAILY_READING"

        private fun dayBounds(now: ZonedDateTime): DayBounds {
            val day = now.toLocalDate()
            return DayBounds(
                day.atStartOfDay(now.zone).toInstant().toEpochMilli(),
                day.plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli(),
            )
        }

        @VisibleForTesting
        internal fun computeNext(from: ZonedDateTime, selectedDayNames: Set<String>, hour: Int, minute: Int): ZonedDateTime {
            val time = LocalTime.of(hour, minute)
            val today = from.toLocalDate()
            for (offset in 0L..7L) {
                val day = today.plusDays(offset)
                if (day.dayOfWeek.name !in selectedDayNames) continue
                val candidate = day.atTime(time).atZone(from.zone)
                if (!candidate.isBefore(from)) return candidate
            }
            return today.plusDays(1).atTime(time).atZone(from.zone)
        }
    }
}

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

    private val activeDay = combine(today, settings.currentUserId) { bounds, userId -> bounds to userId }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(scope: CoroutineScope) {
        // Retire persisted jobs from builds that used WorkManager for the clock schedule.
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        scope.launch {
            combine(configuration, settings.walkReminderEnabled, ::Pair)
                .distinctUntilChanged().collect { rescheduleNext() }
        }
        scope.launch {
            activeDay
                .flatMapLatest { (bounds, userId) ->
                    if (userId == null) flowOf(false) else repository.observeHasReading(userId, bounds.start, bounds.end)
                }
                .collect { lock.withLock { refreshNotification(now(), configuration.first()) } }
        }
        scope.launch {
            activeDay.flatMapLatest { (bounds, userId) ->
                if (userId == null) flowOf(false) else repository.observeHasWalkLog(userId, bounds.epochDay)
            }.collect { lock.withLock { refreshWalkNotification(now(), settings.walkReminderEnabled.first()) } }
        }
    }

    /** Reconcile after a clock alarm, configuration change, or device restart. */
    suspend fun rescheduleNext() = lock.withLock {
        val now = now()
        today.value = dayBounds(now)
        val config = configuration.first()
        val walkEnabled = settings.walkReminderEnabled.first()
        val next = listOfNotNull(
            if (config.enabled && config.days.isNotEmpty())
                computeNext(now.plusNanos(1), config.days, config.time.hour, config.time.minute) else null,
            if (walkEnabled) computeNext(now.plusNanos(1), ALL_DAYS, WALK_TIME.hour, WALK_TIME.minute) else null,
        ).minOrNull()
        if (next == null) alarms.cancel(alarmIntent()) else scheduleAt(next)
        refreshNotification(now, config)
        refreshWalkNotification(now, walkEnabled)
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

    private suspend fun refreshWalkNotification(now: ZonedDateTime, enabled: Boolean) {
        val userId = settings.currentUserId.first()
        val bounds = dayBounds(now)
        val due = !now.isBefore(now.toLocalDate().atTime(WALK_TIME).atZone(now.zone))
        if (!enabled || !due || userId == null || repository.observeHasWalkLog(userId, bounds.epochDay).first()) {
            notifications.cancel(WALK_NOTIFICATION_ID)
        } else {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(silentChannel(WALK_CHANNEL_ID, R.string.walk_reminder_channel))
            postReminder(
                WALK_NOTIFICATION_ID, WALK_CHANNEL_ID, R.string.walk_reminder_title,
                context.getString(R.string.walk_reminder_body), bounds.end - now.toInstant().toEpochMilli(),
                MainActivity.ACTION_OPEN_WALK_LOG,
            )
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
        val manager = context.getSystemService(NotificationManager::class.java)
        val legacyChannel = manager.getNotificationChannel(LEGACY_CHANNEL_ID)
        if (legacyChannel?.importance == NotificationManager.IMPORTANCE_NONE) return

        // Android retains channel importance across updates, so use a new ID for the shade entry.
        manager.createNotificationChannel(silentChannel(CHANNEL_ID, R.string.reminder_channel_name))
        if (legacyChannel != null) manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        val content = customText.ifBlank { context.getString(R.string.reminder_missing_reading_body) }
        postReminder(NOTIFICATION_ID, CHANNEL_ID, R.string.reminder_missing_reading_title, content, untilMidnight)
    }

    private fun silentChannel(id: String, name: Int) = NotificationChannel(
        id, context.getString(name), NotificationManager.IMPORTANCE_DEFAULT,
    ).apply {
        setSound(null, null)
        enableVibration(false)
    }

    private fun postReminder(
        id: Int, channel: String, title: Int, content: String, untilMidnight: Long, action: String? = null,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val intent = Intent(context, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (action != null) intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openApp = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_foreground)
            .setContentTitle(context.getString(title))
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(untilMidnight)
        // Keep the walk's direct tap action out of Android's automatic app summary.
        if (id == WALK_NOTIFICATION_ID) builder.setGroup(WALK_CHANNEL_ID)
        notifications.notify(id, builder.build())
    }

    private data class Configuration(val enabled: Boolean, val days: Set<String>, val time: LocalTime, val text: String)
    private data class DayBounds(val epochDay: Long, val start: Long, val end: Long)

    companion object {
        internal const val WORK_NAME = "daily_reminder_work"
        internal const val CHANNEL_ID = "daily_measurement_reminder"
        internal const val LEGACY_CHANNEL_ID = "silent_measurement_reminder"
        internal const val NOTIFICATION_ID = 1001
        internal const val WALK_CHANNEL_ID = "daily_walk_reminder"
        internal const val WALK_NOTIFICATION_ID = 1002
        internal const val ACTION_REMINDER = "com.health.openscale.action.CHECK_DAILY_READING"
        private val WALK_TIME = LocalTime.of(10, 0)
        private val ALL_DAYS = java.time.DayOfWeek.entries.map { it.name }.toSet()

        private fun dayBounds(now: ZonedDateTime): DayBounds {
            val day = now.toLocalDate()
            return DayBounds(
                day.toEpochDay(),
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

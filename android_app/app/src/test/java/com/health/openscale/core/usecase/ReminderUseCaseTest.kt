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
package com.health.openscale.core.usecase

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.health.openscale.core.data.ActivityLevel
import com.health.openscale.core.data.GenderType
import com.health.openscale.core.data.Measurement
import com.health.openscale.core.data.MeasurementType
import com.health.openscale.core.data.MeasurementValue
import com.health.openscale.core.data.UnitType
import com.health.openscale.core.data.User
import com.health.openscale.core.data.WalkLog
import com.health.openscale.core.data.WalkPace
import com.health.openscale.core.database.AppDatabase
import com.health.openscale.core.database.DatabaseRepository
import com.health.openscale.core.facade.SettingsFacadeImpl
import com.health.openscale.testutil.RoomTestSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderUseCaseTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var repo: DatabaseRepository
    private lateinit var settings: SettingsFacadeImpl
    private lateinit var reminder: ReminderUseCase
    private var userId = 0

    @Before
    fun setUp() = runBlocking {
        db = RoomTestSupport.inMemory(app)
        repo = RoomTestSupport.repositoryFor(db)
        settings = RoomTestSupport.settingsFacadeFor(
            CoroutineScope(SupervisorJob() + Dispatchers.IO),
            File(app.cacheDir, "reminder-${System.nanoTime()}.preferences_pb"),
        )
        reminder = RoomTestSupport.reminderUseCaseFor(app, repo, settings)
        userId = repo.insertUser(
            User(
                name = "u", birthDate = 0L, gender = GenderType.MALE, heightCm = 175f,
                activityLevel = ActivityLevel.MODERATE, useAssistedWeighing = false,
            )
        ).toInt()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun reminderDisabled_isNotNeeded() = runBlocking {
        settings.setReminderEnabled(false)
        assertThat(reminder.isReminderNeeded()).isFalse()
    }

    @Test
    fun enabledButNoSelectedUser_isNotNeeded() = runBlocking {
        settings.setReminderEnabled(true)
        // currentUserId stays null
        assertThat(reminder.isReminderNeeded()).isFalse()
    }

    @Test
    fun enabledWithUserButNoMeasurements_isNeeded() = runBlocking {
        settings.setReminderEnabled(true)
        settings.setCurrentUserId(userId)
        assertThat(reminder.isReminderNeeded()).isTrue()
    }

    @Test
    fun anyNumericReadingTodaySatisfiesReminderEvenIfAnEmptyEntryIsNewer() = runBlocking {
        settings.setCurrentUserId(userId)
        repo.insertAllMeasurementTypes(MeasurementType.seedRows())
        val now = ZonedDateTime.parse("2026-12-13T10:00:00+11:00[Australia/Melbourne]")
        val typeId = repo.getAllMeasurementTypes().first().first { it.key == MeasurementType.BODY_FAT }.id
        val reading = MeasurementValue(measurementId = 0, typeId = typeId, floatValue = 21f)
        fun measurement(time: ZonedDateTime) = Measurement(userId = userId, timestamp = time.toInstant().toEpochMilli())

        repo.insertMeasurementsWithValues(listOf(
            measurement(now.minusDays(1)) to listOf(reading),
            measurement(now.minusMinutes(5)) to emptyList(),
        ))
        assertThat(reminder.isReminderNeeded(now)).isTrue()
        val today = measurement(now.minusHours(2))
        val (inserted, _) = repo.insertMeasurementsWithValues(listOf(today to listOf(reading)))
        assertThat(reminder.isReminderNeeded(now)).isFalse()

        repo.deleteMeasurement(today.copy(id = inserted.single().toInt()))
        assertThat(reminder.isReminderNeeded(now)).isTrue()
    }

    @Test
    fun nextReminderKeepsTenAmAcrossDaylightSavingChange() {
        val now = ZonedDateTime.parse("2026-10-03T10:00:01+10:00[Australia/Melbourne]")
        val next = ReminderUseCase.computeNext(now, setOf("SATURDAY", "SUNDAY"), 10, 0)
        assertThat(next).isEqualTo(ZonedDateTime.parse("2026-10-04T10:00:00+11:00[Australia/Melbourne]"))
    }

    @Test
    fun reminderMigratesToAnUngroupedChannelWithoutSoundOrVibration() = runBlocking {
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            ReminderUseCase.LEGACY_CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_LOW,
        ))

        postDueReminder()

        val notification = manager.activeNotifications.single().notification
        assertThat(notification.group).isNull()
        assertThat(notification.flags and Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
        val channel = manager.getNotificationChannel(notification.channelId)
        assertThat(channel.id).isEqualTo(ReminderUseCase.CHANNEL_ID)
        assertThat(channel.importance).isEqualTo(NotificationManager.IMPORTANCE_DEFAULT)
        assertThat(channel.sound).isNull()
        assertThat(channel.shouldVibrate()).isFalse()
        assertThat(manager.getNotificationChannel(ReminderUseCase.LEGACY_CHANNEL_ID)).isNull()
    }

    @Test
    fun reminderPreservesAnExplicitlyBlockedChannel() = runBlocking {
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            ReminderUseCase.LEGACY_CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_NONE,
        ))

        postDueReminder()

        assertThat(manager.activeNotifications).isEmpty()
        assertThat(manager.getNotificationChannel(ReminderUseCase.CHANNEL_ID)).isNull()
    }

    @Test
    fun walkReminderDeepLinksSilentlyAndClearsForAShortWalkOrASkip() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        settings.setCurrentUserId(userId)
        val now = ZonedDateTime.now().withHour(10).withMinute(0).withSecond(0)
        val due = ReminderUseCase(app, settings, repo, Clock.fixed(now.toInstant(), now.zone))
        val early = ReminderUseCase(app, settings, repo, Clock.fixed(now.minusMinutes(1).toInstant(), now.zone))
        val manager = app.getSystemService(NotificationManager::class.java)
        early.rescheduleNext()
        assertThat(manager.activeNotifications).isEmpty()
        due.rescheduleNext()
        val reminder = manager.activeNotifications.single { it.id == ReminderUseCase.WALK_NOTIFICATION_ID }
        assertThat(manager.activeNotifications.map { it.id }).contains(ReminderUseCase.NOTIFICATION_ID)
        assertThat(reminder.notification.group).isEqualTo(ReminderUseCase.WALK_CHANNEL_ID)
        assertThat(shadowOf(reminder.notification.contentIntent).savedIntent.action)
            .isEqualTo(com.health.openscale.MainActivity.ACTION_OPEN_WALK_LOG)
        val channel = manager.getNotificationChannel(reminder.notification.channelId)
        assertThat(channel.sound).isNull()
        assertThat(channel.shouldVibrate()).isFalse()

        repo.saveWalkLog(userId, now.toLocalDate(), 25)
        due.rescheduleNext()
        assertThat(manager.activeNotifications.single().id).isEqualTo(ReminderUseCase.NOTIFICATION_ID)
        repo.saveWalkLog(userId, now.toLocalDate(), 0)
        due.rescheduleNext()
        assertThat(manager.activeNotifications.single().id).isEqualTo(ReminderUseCase.NOTIFICATION_ID)
        repo.deleteWalkLog(userId, now.toLocalDate().toEpochDay())
        due.rescheduleNext()
        assertThat(manager.activeNotifications.map { it.id }).contains(ReminderUseCase.WALK_NOTIFICATION_ID)
    }

    @Test
    fun walkHistoryUsesWeightFromThatDayOrEarlierAndConvertsPounds() = runBlocking {
        repo.insertAllMeasurementTypes(MeasurementType.seedRows().map {
            if (it.key == MeasurementType.WEIGHT) it.copy(unit = UnitType.LB) else it
        })
        val weight = repo.getAllMeasurementTypes().first().single { it.key == MeasurementType.WEIGHT }
        val day = LocalDate.now().minusDays(1)
        val zone = ZoneId.systemDefault()
        val weights = listOf(day.minusDays(1) to 176.3698f, day.plusDays(1) to 250f)
        repo.insertMeasurementsWithValues(weights.map { (date, pounds) ->
            val time = date.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
            Measurement(userId = userId, timestamp = time) to listOf(
                MeasurementValue(measurementId = 0, typeId = weight.id, floatValue = pounds),
            )
        })

        repo.saveWalkLog(userId, day.minusDays(2), 60)
        repo.saveWalkLog(userId, day, 60)
        var history = repo.observeWalkLogs(userId).first()
        assertThat(history).hasSize(2)
        assertThat(history.first().epochDay).isEqualTo(day.toEpochDay())
        assertThat(history.first().activeKilojoules!!).isWithin(0.1).of(937.216)
        assertThat(history.last().activeKilojoules).isNull()

        repo.saveWalkLog(userId, day, 0)
        history = repo.observeWalkLogs(userId).first()
        assertThat(history).hasSize(2)
        assertThat(history.first().minutes).isEqualTo(0)
        assertThat(history.first().activeKilojoules).isEqualTo(0.0)
    }

    @Test
    fun aSavedWalkKeepsTheSamePaceAndManualWeightAsThePreview() = runBlocking {
        val today = LocalDate.now()
        assertThat(repo.observeWeightKgForWalk(userId, today).first()).isNull()
        assertThat(WalkLog.estimateActiveKilojoules(60, 80.0, WalkPace.SLOW)!!).isWithin(0.01).of(602.496)
        val preview = WalkLog.estimateActiveKilojoules(60, 80.0, WalkPace.BRISK)
        assertThat(preview!!).isWithin(0.01).of(1271.936)
        assertThat(repo.observeWalkLogs(userId).first()).isEmpty()

        repo.saveWalkLog(userId, today, 60, WalkPace.BRISK, weightKg = 80.0)

        val saved = repo.observeWalkLogs(userId).first().single()
        assertThat(saved.pace).isEqualTo(WalkPace.BRISK)
        assertThat(saved.estimateWeightKg).isEqualTo(80.0)
        assertThat(saved.activeKilojoules).isEqualTo(preview)
        assertThat(repo.observeWeightKgForWalk(userId, today).first()).isNull()
    }

    private suspend fun postDueReminder() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        settings.setCurrentUserId(userId)
        settings.setWalkReminderEnabled(false)
        val now = ZonedDateTime.now().withHour(11)
        val clock = Clock.fixed(now.toInstant(), ZoneId.systemDefault())
        ReminderUseCase(app, settings, repo, clock).rescheduleNext()
    }
}

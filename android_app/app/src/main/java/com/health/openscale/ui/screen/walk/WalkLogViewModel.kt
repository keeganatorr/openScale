package com.health.openscale.ui.screen.walk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.health.openscale.core.data.WalkLog
import com.health.openscale.core.data.WalkPace
import com.health.openscale.core.database.DatabaseRepository
import com.health.openscale.core.facade.SettingsFacade
import com.health.openscale.core.usecase.ReminderUseCase
import com.health.openscale.core.utils.LogManager
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class WalkLogViewModel @Inject constructor(
    private val repository: DatabaseRepository,
    private val settings: SettingsFacade,
    private val reminders: ReminderUseCase,
) : ViewModel() {
    data class Log(val userId: Int?, val entries: List<WalkLog> = emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val log = settings.currentUserId.distinctUntilChanged().flatMapLatest { userId ->
        if (userId == null) flowOf(Log(null))
        else repository.observeWalkLogs(userId).map { Log(userId, it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val reminderEnabled = settings.walkReminderEnabled
    private val _saving = MutableStateFlow(false)
    val saving = _saving.asStateFlow()
    private val _saveFailed = MutableStateFlow(false)
    val saveFailed = _saveFailed.asStateFlow()

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setWalkReminderEnabled(enabled) }
    }

    fun refreshReminders() {
        viewModelScope.launch { reminders.rescheduleNext() }
    }

    fun observeWeightKg(userId: Int, date: LocalDate) = repository.observeWeightKgForWalk(userId, date)

    fun save(userId: Int, date: LocalDate, minutes: Int, pace: WalkPace, weightKg: Double?, onSaved: () -> Unit) = write(onSaved) {
        repository.saveWalkLog(userId, date, minutes, pace, weightKg)
    }

    fun delete(userId: Int, epochDay: Long, onDeleted: () -> Unit) = write(onDeleted) {
        repository.deleteWalkLog(userId, epochDay)
    }

    private fun write(onSuccess: () -> Unit, update: suspend () -> Unit) {
        if (!_saving.compareAndSet(expect = false, update = true)) return
        _saveFailed.value = false
        viewModelScope.launch {
            try {
                update()
                onSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                LogManager.e("WalkLog", "Failed to update the walk log", error)
                _saveFailed.value = true
            } finally {
                _saving.value = false
            }
        }
    }
}

package com.health.openscale.core.update

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
internal class AppUpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val updates: AppUpdates,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        updates.check()
        return Result.success()
    }
}

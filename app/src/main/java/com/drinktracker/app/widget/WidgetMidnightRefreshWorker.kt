package com.drinktracker.app.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class WidgetMidnightRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        runCatching { DrinkCountWidgetUpdater.refreshAll(applicationContext) }
        runCatching { DrinkCountWidgetUpdater.scheduleNextMidnightRefresh(applicationContext) }
        return Result.success()
    }
}

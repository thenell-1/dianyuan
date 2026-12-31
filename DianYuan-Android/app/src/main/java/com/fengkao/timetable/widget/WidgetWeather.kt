package com.fengkao.timetable.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fengkao.timetable.BuildConfig
import com.fengkao.timetable.TimetableApp
import java.util.concurrent.TimeUnit

object WidgetWeather {
    internal fun enqueue(context: Context, delayMillis: Long) {
        if (BuildConfig.BUILD_TYPE == "demo") return
        val request = OneTimeWorkRequestBuilder<WidgetWeatherWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(delayMillis.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("desktop_weather", ExistingWorkPolicy.KEEP, request)
    }
}

class WidgetWeatherWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (!WidgetAppearance.load(applicationContext).weather || !BaseWidgetProvider.anyBound(applicationContext)) return Result.success()
        val weather = (applicationContext as TimetableApp).container.weather
        weather.refresh()
        WidgetUpdater.updateAll(applicationContext, enqueueWeather = false)
        return Result.success()
    }
}

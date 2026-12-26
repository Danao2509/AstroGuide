package com.astroguide.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.astroguide.app.R
import com.astroguide.app.data.remote.OpenMeteoApi
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime
import java.time.Duration
import kotlin.math.abs

class ObservationReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val latitude = inputData.getDouble("latitude", 48.99)
        val longitude = inputData.getDouble("longitude", 2.10)
        var title = "AstroGuide — prépare ton télescope"
        var message = "Ta session approche. Consulte Ma soirée pour retrouver tes cibles et tes oculaires."
        try {
            val hourly = runBlocking { OpenMeteoApi.create().forecast(latitude, longitude).hourly }
            if (hourly != null && hourly.time.isNotEmpty()) {
                val now = LocalDateTime.now()
                val index = hourly.time.indices.minByOrNull { i -> abs(Duration.between(LocalDateTime.parse(hourly.time[i]), now).toMinutes()) } ?: 0
                val clouds = hourly.cloud_cover.getOrNull(index) ?: 100
                val rain = hourly.precipitation_probability.getOrNull(index) ?: 0
                val wind = hourly.wind_speed_10m.getOrNull(index) ?: 0.0
                when {
                    clouds >= 70 || rain >= 40 || wind >= 30.0 -> {
                        title = "AstroGuide — météo défavorable"
                        message = "Observation compromise : nuages " + clouds + " %, pluie " + rain + " %, vent " + wind.toInt() + " km/h. Vérifie les conditions avant de sortir le télescope."
                    }
                    clouds >= 40 || rain >= 20 || wind >= 20.0 -> {
                        title = "AstroGuide — météo mitigée"
                        message = "Conditions moyennes : nuages " + clouds + " %, pluie " + rain + " %, vent " + wind.toInt() + " km/h. Vérifie le ciel avant ta session."
                    }
                }
            }
        } catch (_: Exception) {
            title = "AstroGuide — vérifie la météo"
            message = "La météo n’a pas pu être actualisée. Consulte l’accueil avant de préparer ton observation."
        }
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "astroguide_observation"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channel, "Rappels d’observation", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val notification = NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        manager.notify(7301, notification)
        return Result.success()
    }
}
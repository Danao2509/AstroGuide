package com.astroguide.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.astroguide.app.R

class ObservationReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "astroguide_observation"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channel, "Rappels d’observation", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val notification = NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AstroGuide — prépare ton télescope")
            .setContentText("Ta session approche. Consulte Ma soirée pour retrouver tes cibles et tes oculaires.")
            .setAutoCancel(true)
            .build()
        manager.notify(7301, notification)
        return Result.success()
    }
}

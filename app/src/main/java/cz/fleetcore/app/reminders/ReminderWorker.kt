package cz.fleetcore.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cz.fleetcore.app.FleetApplication
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getLong("eventId", -1L)
        if (eventId <= 0) return Result.success()

        val app = applicationContext as FleetApplication
        val event = app.repository.getEvent(eventId) ?: return Result.success()
        val vehicle = app.repository.getVehicle(event.vehicleId) ?: return Result.success()

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Termíny vozidel",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        if (ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val date = SimpleDateFormat("d. M. yyyy", Locale.getDefault())
            .format(Date(event.dueDateMillis))

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("${vehicle.plate}: ${event.title}")
            .setContentText("Termín: $date")
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext)
            .notify((eventId % Int.MAX_VALUE).toInt(), notification)

        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "fleet_due_dates"
    }
}

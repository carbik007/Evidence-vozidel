package cz.fleetcore.app.reminders

import android.content.Context
import androidx.work.*
import cz.fleetcore.app.data.FleetEventEntity
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    fun cancel(context: Context, eventId: Long) {
        WorkManager.getInstance(context).cancelAllWorkByTag("fleet_event_$eventId")
    }

    fun schedule(context: Context, event: FleetEventEntity, eventId: Long) {
        event.reminderDays
            .split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .distinct()
            .forEach { day ->
                val delay = event.dueDateMillis -
                    TimeUnit.DAYS.toMillis(day) -
                    System.currentTimeMillis()

                if (delay <= 0) return@forEach

                val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf("eventId" to eventId))
                    .addTag("fleet_event_$eventId")
                    .build()

                WorkManager.getInstance(context).enqueueUniqueWork(
                    "fleet_event_${eventId}_$day",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
    }
}

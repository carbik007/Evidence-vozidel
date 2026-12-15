package cz.fleetcore.app.calendar

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import cz.fleetcore.app.data.FleetEventEntity
import cz.fleetcore.app.data.VehicleEntity
import java.util.concurrent.TimeUnit

object CalendarHelper {
    fun add(context: Context, vehicle: VehicleEntity, event: FleetEventEntity) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "${vehicle.plate} – ${event.title}")
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                "${vehicle.makeModel}\n${event.note}"
            )
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.dueDateMillis)
            putExtra(
                CalendarContract.EXTRA_EVENT_END_TIME,
                event.dueDateMillis + TimeUnit.HOURS.toMillis(1)
            )
        }
        context.startActivity(intent)
    }
}

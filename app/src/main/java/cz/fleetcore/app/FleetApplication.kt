package cz.fleetcore.app

import android.app.Application
import cz.fleetcore.app.data.FleetDatabase
import cz.fleetcore.app.data.FleetRepository

class FleetApplication : Application() {
    val database by lazy { FleetDatabase.get(this) }
    val repository by lazy { FleetRepository(database.fleetDao()) }
}

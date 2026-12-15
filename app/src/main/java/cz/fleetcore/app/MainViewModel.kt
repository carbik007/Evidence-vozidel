package cz.fleetcore.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.fleetcore.app.data.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as FleetApplication).repository

    val vehicles = repo.vehicles.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val allEvents = repo.allEvents.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val allServices = repo.allServices.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    fun vehicle(id: Long) = repo.vehicle(id)
    fun services(id: Long) = repo.services(id)
    fun events(id: Long) = repo.events(id)

    fun addVehicle(v: VehicleEntity, done: (Long) -> Unit) {
        viewModelScope.launch { done(repo.addVehicle(v)) }
    }

    fun updateVehicle(v: VehicleEntity, done: () -> Unit = {}) {
        viewModelScope.launch {
            repo.updateVehicle(v)
            done()
        }
    }

    fun deleteVehicle(v: VehicleEntity, done: () -> Unit) {
        viewModelScope.launch {
            repo.deleteVehicle(v)
            done()
        }
    }

    fun addService(r: ServiceRecordEntity, done: () -> Unit) {
        viewModelScope.launch {
            repo.addService(r)
            done()
        }
    }

    fun updateService(r: ServiceRecordEntity, done: () -> Unit = {}) {
        viewModelScope.launch {
            repo.updateService(r)
            done()
        }
    }

    fun deleteService(r: ServiceRecordEntity, done: () -> Unit = {}) {
        viewModelScope.launch {
            repo.deleteService(r)
            done()
        }
    }

    fun addEvent(e: FleetEventEntity, done: (Long) -> Unit) {
        viewModelScope.launch { done(repo.addEvent(e)) }
    }

    fun updateEvent(e: FleetEventEntity, done: () -> Unit = {}) {
        viewModelScope.launch {
            repo.updateEvent(e)
            done()
        }
    }

    fun deleteEvent(e: FleetEventEntity, done: () -> Unit = {}) {
        viewModelScope.launch {
            repo.deleteEvent(e)
            done()
        }
    }
}

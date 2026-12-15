package cz.fleetcore.app.data

class FleetRepository(private val dao: FleetDao) {
    val vehicles = dao.vehicles()
    val allEvents = dao.allEvents()
    val allServices = dao.allServiceRecords()

    fun vehicle(id: Long) = dao.vehicle(id)
    fun services(id: Long) = dao.serviceRecords(id)
    fun events(id: Long) = dao.eventsForVehicle(id)

    suspend fun addVehicle(v: VehicleEntity) = dao.insertVehicle(v)
    suspend fun updateVehicle(v: VehicleEntity) = dao.updateVehicle(v)
    suspend fun deleteVehicle(v: VehicleEntity) = dao.deleteVehicle(v)
    suspend fun addService(r: ServiceRecordEntity) = dao.insertService(r)
    suspend fun updateService(r: ServiceRecordEntity) = dao.updateService(r)
    suspend fun deleteService(r: ServiceRecordEntity) = dao.deleteService(r)
    suspend fun addEvent(e: FleetEventEntity) = dao.insertEvent(e)
    suspend fun updateEvent(e: FleetEventEntity) = dao.updateEvent(e)
    suspend fun deleteEvent(e: FleetEventEntity) = dao.deleteEvent(e)
    suspend fun getEvent(id: Long) = dao.getEvent(id)
    suspend fun getVehicle(id: Long) = dao.getVehicle(id)
}

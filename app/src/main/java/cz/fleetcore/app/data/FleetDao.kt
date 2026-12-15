package cz.fleetcore.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FleetDao {
    @Query("SELECT * FROM vehicles ORDER BY createdAt DESC")
    fun vehicles(): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles WHERE id=:id LIMIT 1")
    fun vehicle(id: Long): Flow<VehicleEntity?>

    @Query("SELECT * FROM vehicles WHERE id=:id LIMIT 1")
    suspend fun getVehicle(id: Long): VehicleEntity?

    @Query("SELECT * FROM vehicles ORDER BY createdAt DESC")
    suspend fun getAllVehicles(): List<VehicleEntity>

    @Insert
    suspend fun insertVehicle(vehicle: VehicleEntity): Long

    @Update
    suspend fun updateVehicle(vehicle: VehicleEntity)

    @Delete
    suspend fun deleteVehicle(vehicle: VehicleEntity)

    @Query("SELECT * FROM service_records WHERE vehicleId=:vehicleId ORDER BY dateMillis DESC")
    fun serviceRecords(vehicleId: Long): Flow<List<ServiceRecordEntity>>

    @Query("SELECT * FROM service_records ORDER BY dateMillis DESC")
    fun allServiceRecords(): Flow<List<ServiceRecordEntity>>

    @Query("SELECT * FROM service_records ORDER BY dateMillis DESC")
    suspend fun getAllServices(): List<ServiceRecordEntity>

    @Insert
    suspend fun insertService(record: ServiceRecordEntity): Long

    @Update
    suspend fun updateService(record: ServiceRecordEntity)

    @Delete
    suspend fun deleteService(record: ServiceRecordEntity)

    @Query("SELECT * FROM fleet_events WHERE vehicleId=:vehicleId ORDER BY dueDateMillis ASC")
    fun eventsForVehicle(vehicleId: Long): Flow<List<FleetEventEntity>>

    @Query("SELECT * FROM fleet_events ORDER BY dueDateMillis ASC")
    fun allEvents(): Flow<List<FleetEventEntity>>

    @Query("SELECT * FROM fleet_events ORDER BY dueDateMillis ASC")
    suspend fun getAllEventsList(): List<FleetEventEntity>

    @Insert
    suspend fun insertEvent(event: FleetEventEntity): Long

    @Update
    suspend fun updateEvent(event: FleetEventEntity)

    @Delete
    suspend fun deleteEvent(event: FleetEventEntity)

    @Query("SELECT * FROM fleet_events WHERE id=:id LIMIT 1")
    suspend fun getEvent(id: Long): FleetEventEntity?

    @Query("DELETE FROM fleet_events")
    suspend fun clearEvents()

    @Query("DELETE FROM service_records")
    suspend fun clearServices()

    @Query("DELETE FROM vehicles")
    suspend fun clearVehicles()
}

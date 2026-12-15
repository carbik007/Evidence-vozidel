package cz.fleetcore.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "vehicles")
data class VehicleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val plate: String,
    val makeModel: String,
    val description: String,
    val photoUri: String? = null,
    val year: Int? = null,
    val currentKm: Int? = null,

    // VIN import
    val vin: String = "",
    val manufacturer: String = "",
    val model: String = "",
    val vehicleType: String = "",
    val bodyClass: String = "",
    val fuelType: String = "",
    val displacementL: String = "",
    val cylinders: String = "",
    val enginePowerKw: String = "",
    val transmission: String = "",
    val driveType: String = "",
    val plantCountry: String = "",

    // Doklady / provoz
    val insuranceCompany: String = "",
    val insuranceValidToMillis: Long? = null,
    val tirePressureNote: String = "",

    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "service_records",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("vehicleId")]
)
data class ServiceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val title: String,
    val dateMillis: Long,
    val km: Int? = null,
    val price: Double? = null,
    val note: String = "",
    val attachmentUri: String? = null,
    val nextDueDateMillis: Long? = null,
    val nextDueKm: Int? = null
)

@Entity(
    tableName = "fleet_events",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("vehicleId"), Index("dueDateMillis")]
)
data class FleetEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val title: String,
    val dueDateMillis: Long,
    val note: String = "",
    val reminderDays: String = "30,7,1",
    val dueKm: Int? = null
)

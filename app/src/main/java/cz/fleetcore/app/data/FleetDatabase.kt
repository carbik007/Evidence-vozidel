package cz.fleetcore.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [VehicleEntity::class, ServiceRecordEntity::class, FleetEventEntity::class],
    version = 5,
    exportSchema = false
)
abstract class FleetDatabase : RoomDatabase() {
    abstract fun fleetDao(): FleetDao

    companion object {
        @Volatile private var INSTANCE: FleetDatabase? = null

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vehicles ADD COLUMN tirePressureNote TEXT NOT NULL DEFAULT ''")
            }
        }

        fun get(context: Context): FleetDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FleetDatabase::class.java,
                    "fleet_core.db"
                ).addMigrations(MIGRATION_4_5).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}

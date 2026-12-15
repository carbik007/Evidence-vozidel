package cz.fleetcore.app

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import cz.fleetcore.app.data.*
import cz.fleetcore.app.reminders.ReminderScheduler
import cz.fleetcore.app.settings.AppSettings
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupManager {
    suspend fun writeBackup(context: Context, output: Uri) {
        val dao = FleetDatabase.get(context).fleetDao()
        val vehicles = dao.getAllVehicles()
        val services = dao.getAllServices()
        val events = dao.getAllEventsList()

        context.contentResolver.openOutputStream(output)?.use { raw ->
            ZipOutputStream(raw).use { zip ->
                val root = JSONObject().apply {
                    put("format", 1)
                    put("app", "FleetCore")
                    put("version", BuildConfig.VERSION_NAME)
                    put("language", AppSettings.language(context).first())
                    put("appearance", AppSettings.appearance(context).first())
                    put("vehicles", JSONArray())
                    put("services", JSONArray())
                    put("events", JSONArray())
                }

                val vehicleArray = root.getJSONArray("vehicles")
                vehicles.forEach { v ->
                    val o = vehicleJson(v)
                    val media = addUriToZip(context, zip, v.photoUri, "media/vehicle_${v.id}.jpg")
                    if (media != null) o.put("backupPhoto", media)
                    vehicleArray.put(o)
                }

                val serviceArray = root.getJSONArray("services")
                services.forEach { s ->
                    val o = serviceJson(s)
                    val media = addUriToZip(context, zip, s.attachmentUri, "media/service_${s.id}.bin")
                    if (media != null) o.put("backupAttachment", media)
                    serviceArray.put(o)
                }

                val eventArray = root.getJSONArray("events")
                events.forEach { eventArray.put(eventJson(it)) }

                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write(root.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        } ?: error("Nelze otevřít cílový soubor")
    }

    suspend fun restoreBackup(context: Context, source: Uri) {
        val tempDir = File(context.cacheDir, "fleet_restore_${System.currentTimeMillis()}").apply { mkdirs() }
        var backupJson: String? = null

        context.contentResolver.openInputStream(source)?.use { raw ->
            ZipInputStream(raw).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        if (entry.name == "backup.json") {
                            backupJson = zip.readBytes().toString(Charsets.UTF_8)
                        } else if (entry.name.startsWith("media/")) {
                            val out = File(tempDir, entry.name.substringAfterLast('/'))
                            out.outputStream().use { zip.copyTo(it) }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: error("Nelze otevřít zálohu")

        val root = JSONObject(backupJson ?: error("Záloha neobsahuje backup.json"))
        require(root.optString("app") == "FleetCore") { "Neplatný soubor zálohy" }

        val vehicleArray = root.getJSONArray("vehicles")
        val serviceArray = root.getJSONArray("services")
        val eventArray = root.getJSONArray("events")

        val dao = FleetDatabase.get(context).fleetDao()
        dao.clearEvents()
        dao.clearServices()
        dao.clearVehicles()

        val idMap = mutableMapOf<Long, Long>()
        for (i in 0 until vehicleArray.length()) {
            val o = vehicleArray.getJSONObject(i)
            val oldId = o.getLong("id")
            val photoUri = restoreMedia(context, tempDir, o.optString("backupPhoto"), "vehicle_${oldId}.jpg")
            val newId = dao.insertVehicle(vehicleFromJson(o, photoUri))
            idMap[oldId] = newId
        }

        for (i in 0 until serviceArray.length()) {
            val o = serviceArray.getJSONObject(i)
            val mappedId = idMap[o.getLong("vehicleId")] ?: continue
            val attachment = restoreMedia(context, tempDir, o.optString("backupAttachment"), "service_${o.getLong("id")}.bin")
            dao.insertService(serviceFromJson(o, mappedId, attachment))
        }

        for (i in 0 until eventArray.length()) {
            val o = eventArray.getJSONObject(i)
            val mappedId = idMap[o.getLong("vehicleId")] ?: continue
            val restored = eventFromJson(o, mappedId)
            val newEventId = dao.insertEvent(restored)
            ReminderScheduler.schedule(context, restored, newEventId)
        }
        AppSettings.saveLanguage(context, root.optString("language", "cs"))
        AppSettings.saveAppearance(context, root.optString("appearance", "light"))
        tempDir.deleteRecursively()
    }

    private fun addUriToZip(context: Context, zip: ZipOutputStream, rawUri: String?, entryName: String): String? {
        if (rawUri.isNullOrBlank()) return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(rawUri))?.use { input ->
                zip.putNextEntry(ZipEntry(entryName))
                input.copyTo(zip)
                zip.closeEntry()
                entryName
            }
        }.getOrNull()
    }

    private fun restoreMedia(context: Context, tempDir: File, backupPath: String, fileName: String): String? {
        if (backupPath.isBlank()) return null
        val source = File(tempDir, backupPath.substringAfterLast('/'))
        if (!source.exists()) return null
        val dir = File(context.filesDir, "backup_restore").apply { mkdirs() }
        val target = File(dir, "${System.currentTimeMillis()}_$fileName")
        source.copyTo(target, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target).toString()
    }

    private fun nullableLong(o: JSONObject, key: String): Long? = if (o.isNull(key)) null else o.optLong(key)
    private fun nullableInt(o: JSONObject, key: String): Int? = if (o.isNull(key)) null else o.optInt(key)
    private fun nullableDouble(o: JSONObject, key: String): Double? = if (o.isNull(key)) null else o.optDouble(key)

    private fun vehicleJson(v: VehicleEntity) = JSONObject().apply {
        put("id", v.id); put("type", v.type); put("plate", v.plate); put("makeModel", v.makeModel); put("description", v.description)
        put("year", v.year); put("currentKm", v.currentKm); put("vin", v.vin); put("manufacturer", v.manufacturer); put("model", v.model)
        put("vehicleType", v.vehicleType); put("bodyClass", v.bodyClass); put("fuelType", v.fuelType); put("displacementL", v.displacementL)
        put("cylinders", v.cylinders); put("enginePowerKw", v.enginePowerKw); put("transmission", v.transmission); put("driveType", v.driveType)
        put("plantCountry", v.plantCountry); put("insuranceCompany", v.insuranceCompany); put("insuranceValidToMillis", v.insuranceValidToMillis)
        put("tirePressureNote", v.tirePressureNote); put("createdAt", v.createdAt)
    }

    private fun serviceJson(s: ServiceRecordEntity) = JSONObject().apply {
        put("id", s.id); put("vehicleId", s.vehicleId); put("title", s.title); put("dateMillis", s.dateMillis); put("km", s.km)
        put("price", s.price); put("note", s.note); put("nextDueDateMillis", s.nextDueDateMillis); put("nextDueKm", s.nextDueKm)
    }

    private fun eventJson(e: FleetEventEntity) = JSONObject().apply {
        put("id", e.id); put("vehicleId", e.vehicleId); put("title", e.title); put("dueDateMillis", e.dueDateMillis); put("note", e.note)
        put("reminderDays", e.reminderDays); put("dueKm", e.dueKm)
    }

    private fun vehicleFromJson(o: JSONObject, photo: String?) = VehicleEntity(
        type=o.optString("type"), plate=o.optString("plate"), makeModel=o.optString("makeModel"), description=o.optString("description"), photoUri=photo,
        year=nullableInt(o,"year"), currentKm=nullableInt(o,"currentKm"), vin=o.optString("vin"), manufacturer=o.optString("manufacturer"), model=o.optString("model"),
        vehicleType=o.optString("vehicleType"), bodyClass=o.optString("bodyClass"), fuelType=o.optString("fuelType"), displacementL=o.optString("displacementL"),
        cylinders=o.optString("cylinders"), enginePowerKw=o.optString("enginePowerKw"), transmission=o.optString("transmission"), driveType=o.optString("driveType"),
        plantCountry=o.optString("plantCountry"), insuranceCompany=o.optString("insuranceCompany"), insuranceValidToMillis=nullableLong(o,"insuranceValidToMillis"), tirePressureNote=o.optString("tirePressureNote"), createdAt=o.optLong("createdAt", System.currentTimeMillis())
    )

    private fun serviceFromJson(o: JSONObject, vehicleId: Long, attachment: String?) = ServiceRecordEntity(
        vehicleId=vehicleId, title=o.optString("title"), dateMillis=o.optLong("dateMillis"), km=nullableInt(o,"km"), price=nullableDouble(o,"price"),
        note=o.optString("note"), attachmentUri=attachment, nextDueDateMillis=nullableLong(o,"nextDueDateMillis"), nextDueKm=nullableInt(o,"nextDueKm")
    )

    private fun eventFromJson(o: JSONObject, vehicleId: Long) = FleetEventEntity(
        vehicleId=vehicleId, title=o.optString("title"), dueDateMillis=o.optLong("dueDateMillis"), note=o.optString("note"),
        reminderDays=o.optString("reminderDays", "30,7,1"), dueKm=nullableInt(o,"dueKm")
    )
}

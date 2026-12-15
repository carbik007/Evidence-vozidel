package cz.fleetcore.app.vin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class VinData(
    val vin: String,
    val make: String = "",
    val model: String = "",
    val modelYear: String = "",
    val vehicleType: String = "",
    val bodyClass: String = "",
    val fuelType: String = "",
    val displacementL: String = "",
    val cylinders: String = "",
    val enginePowerKw: String = "",
    val transmission: String = "",
    val driveType: String = "",
    val plantCountry: String = "",
    val source: String = "",
    val errorText: String = ""
)

object VinDecoder {
    suspend fun decodeWithFallback(rawVin: String, europeanApiKey: String): Result<VinData> =
        withContext(Dispatchers.IO) {
            runCatching {
                val vin = normalizeVin(rawVin)
                require(vin.length == 17) { "VIN musí mít 17 znaků." }

                val nhtsa = decodeNhtsa(vin)
                if (nhtsa.make.isNotBlank() || nhtsa.model.isNotBlank()) {
                    return@runCatching nhtsa.copy(source = "NHTSA vPIC")
                }

                if (europeanApiKey.isBlank()) {
                    return@runCatching nhtsa.copy(
                        source = "NHTSA vPIC",
                        errorText = "NHTSA nevrátila podrobné údaje. Pro evropský fallback zadejte API klíč v Nastavení."
                    )
                }

                val eu = decodeEuropean(vin, europeanApiKey)
                if (eu.make.isNotBlank() || eu.model.isNotBlank()) {
                    eu.copy(source = "European VIN API")
                } else {
                    eu.copy(
                        source = "European VIN API",
                        errorText = eu.errorText.ifBlank { "Evropský VIN zdroj nevrátil podrobné údaje." }
                    )
                }
            }
        }

    private fun normalizeVin(raw: String): String =
        raw.uppercase().filter { it.isLetterOrDigit() }

    private fun decodeNhtsa(vin: String): VinData {
        val encoded = URLEncoder.encode(vin, "UTF-8")
        val url = URL("https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValuesExtended/$encoded?format=json")
        val c = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
        }
        try {
            require(c.responseCode in 200..299) { "NHTSA VIN služba vrátila HTTP ${c.responseCode}." }
            val root = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val arr = root.optJSONArray("Results")
            require(arr != null && arr.length() > 0) { "NHTSA VIN služba nevrátila žádná data." }
            val r = arr.getJSONObject(0)
            return VinData(
                vin = vin,
                make = r.optString("Make"),
                model = r.optString("Model"),
                modelYear = r.optString("ModelYear"),
                vehicleType = r.optString("VehicleType"),
                bodyClass = r.optString("BodyClass"),
                fuelType = r.optString("FuelTypePrimary"),
                displacementL = r.optString("DisplacementL"),
                cylinders = r.optString("EngineCylinders"),
                enginePowerKw = r.optString("EngineKW"),
                transmission = r.optString("TransmissionStyle"),
                driveType = r.optString("DriveType"),
                plantCountry = r.optString("PlantCountry"),
                errorText = r.optString("ErrorText")
            )
        } finally { c.disconnect() }
    }

    private fun decodeEuropean(vin: String, apiKey: String): VinData {
        val encodedVin = URLEncoder.encode(vin, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")

        // Provider adapter for VINDecoder.eu / Vincario style API.
        // Kept isolated so the endpoint/parser can be adjusted if the provider contract differs.
        val url = URL("https://api.vindecoder.eu/3.2/$encodedKey/decode/$encodedVin.json")
        val c = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
        }
        try {
            require(c.responseCode in 200..299) { "European VIN API vrátilo HTTP ${c.responseCode}." }
            val root = JSONObject(c.inputStream.bufferedReader().use { it.readText() })

            fun lookup(obj: JSONObject, vararg keys: String): String {
                for (k in keys) {
                    val v = obj.optString(k)
                    if (v.isNotBlank() && v != "null") return v
                }
                return ""
            }

            val data = when {
                root.optJSONObject("data") != null -> root.getJSONObject("data")
                root.optJSONObject("decode") != null -> root.getJSONObject("decode")
                else -> root
            }

            return VinData(
                vin = vin,
                make = lookup(data, "make", "Make", "manufacturer", "Manufacturer"),
                model = lookup(data, "model", "Model"),
                modelYear = lookup(data, "model_year", "year", "ModelYear", "Year"),
                vehicleType = lookup(data, "vehicle_type", "type", "VehicleType"),
                bodyClass = lookup(data, "body", "body_style", "BodyClass"),
                fuelType = lookup(data, "fuel", "fuel_type", "FuelType"),
                displacementL = lookup(data, "engine_displacement", "displacement", "DisplacementL"),
                cylinders = lookup(data, "cylinders", "engine_cylinders", "EngineCylinders"),
                enginePowerKw = lookup(data, "power_kw", "engine_kw", "EngineKW"),
                transmission = lookup(data, "transmission", "Transmission"),
                driveType = lookup(data, "drive", "drive_type", "DriveType"),
                plantCountry = lookup(data, "country", "plant_country", "PlantCountry"),
                errorText = lookup(data, "error", "message", "ErrorText")
            )
        } finally { c.disconnect() }
    }
}

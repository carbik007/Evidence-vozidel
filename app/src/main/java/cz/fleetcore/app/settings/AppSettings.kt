package cz.fleetcore.app.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "fleet_settings")

object AppSettings {
    private val KEY_EUROPEAN_VIN_API_KEY = stringPreferencesKey("european_vin_api_key")
    private val KEY_LANGUAGE = stringPreferencesKey("app_language")
    private val KEY_APPEARANCE = stringPreferencesKey("app_appearance")

    fun europeanVinApiKey(context: Context): Flow<String> =
        context.dataStore.data.map { it[KEY_EUROPEAN_VIN_API_KEY].orEmpty() }

    suspend fun saveEuropeanVinApiKey(context: Context, key: String) {
        context.dataStore.edit { it[KEY_EUROPEAN_VIN_API_KEY] = key.trim() }
    }

    fun language(context: Context): Flow<String> =
        context.dataStore.data.map { it[KEY_LANGUAGE] ?: "cs" }

    suspend fun saveLanguage(context: Context, language: String) {
        context.dataStore.edit { it[KEY_LANGUAGE] = if (language == "en") "en" else "cs" }
    }

    fun appearance(context: Context): Flow<String> =
        context.dataStore.data.map { it[KEY_APPEARANCE] ?: "light" }

    suspend fun saveAppearance(context: Context, appearance: String) {
        context.dataStore.edit { it[KEY_APPEARANCE] = if (appearance == "dark") "dark" else "light" }
    }
}

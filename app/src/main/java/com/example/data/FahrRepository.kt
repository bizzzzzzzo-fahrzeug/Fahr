package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.cloud.AppRole
import com.example.data.mapbox.StoredPlace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.fahrDataStore: DataStore<Preferences> by preferencesDataStore(name = "fahr_prefs")

@Serializable
data class LocalPreferences(
    val lang: Lang = Lang.DE,
    val selectedRole: AppRole = AppRole.RIDER,
    val savedPlaces: List<StoredPlace> = emptyList(),
    val pickupOverride: StoredPlace? = null,
)

class FahrRepository(private val context: Context) {
    private val prefsKey = stringPreferencesKey("fahr.local.v2")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val prefsFlow: Flow<LocalPreferences> = context.fahrDataStore.data.map { prefs ->
        val raw = prefs[prefsKey] ?: return@map LocalPreferences()
        runCatching { json.decodeFromString<LocalPreferences>(raw) }.getOrDefault(LocalPreferences())
    }

    val langFlow: Flow<Lang> = prefsFlow.map { it.lang }

    val roleFlow: Flow<AppRole> = prefsFlow.map { it.selectedRole }

    suspend fun loadPreferences(): LocalPreferences {
        val raw = context.fahrDataStore.data
            .map { prefs -> prefs[prefsKey] }
            .firstOrNull() ?: return LocalPreferences()
        return runCatching {
            json.decodeFromString<LocalPreferences>(raw)
        }.getOrDefault(LocalPreferences())
    }

    suspend fun updatePreferences(transform: (LocalPreferences) -> LocalPreferences) {
        runCatching {
            context.fahrDataStore.edit { prefs ->
                val current = prefs[prefsKey]
                    ?.let { raw -> runCatching { json.decodeFromString<LocalPreferences>(raw) }.getOrNull() }
                    ?: LocalPreferences()
                prefs[prefsKey] = json.encodeToString(transform(current))
            }
        }
    }

    suspend fun savePreferences(prefsValue: LocalPreferences) {
        runCatching {
            val encoded = json.encodeToString(prefsValue)
            context.fahrDataStore.edit { prefs ->
                prefs[prefsKey] = encoded
            }
        }
    }

    suspend fun saveLanguage(lang: Lang) {
        updatePreferences { it.copy(lang = lang) }
    }

    suspend fun saveSelectedRole(role: AppRole) {
        updatePreferences { it.copy(selectedRole = role) }
    }
}

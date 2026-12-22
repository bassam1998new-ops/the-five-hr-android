package space.thefive.hr.core.push

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.util.UUID

/**
 * Persists one stable install-scoped device identifier in the shared Preferences DataStore.
 * Reuses the app's existing `localePreferencesDataStore` instance so no duplicate DataStore
 * file is ever opened.
 */
interface DeviceIdStore {
    suspend fun getOrCreateDeviceId(): String
}

class DataStoreDeviceIdStore(
    private val dataStore: DataStore<Preferences>,
) : DeviceIdStore {

    override suspend fun getOrCreateDeviceId(): String {
        val existing = dataStore.data.first()[KEY_PUSH_DEVICE_ID]
        if (!existing.isNullOrBlank()) {
            return existing
        }
        val generated = UUID.randomUUID().toString()
        var resolved = generated
        dataStore.edit { prefs ->
            val current = prefs[KEY_PUSH_DEVICE_ID]
            if (current.isNullOrBlank()) {
                prefs[KEY_PUSH_DEVICE_ID] = generated
                resolved = generated
            } else {
                resolved = current
            }
        }
        return resolved
    }

    companion object {
        val KEY_PUSH_DEVICE_ID = stringPreferencesKey("push_device_id")
    }
}

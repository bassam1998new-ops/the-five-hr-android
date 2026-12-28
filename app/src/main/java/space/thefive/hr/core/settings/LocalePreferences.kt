package space.thefive.hr.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.security.MessageDigest

val Context.localePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fivehr_locale_prefs",
)

/**
 * Abstraction for persisted app locale preferences (English LTR / Arabic RTL).
 * Room is intentionally omitted in Slice 0; lightweight preferences live in DataStore.
 */
interface LocalePreferencesStore {
    val isArabic: Flow<Boolean>
    suspend fun setArabic(arabic: Boolean)
    suspend fun currentLanguageTag(): String = if (isArabic.first()) "ar" else "en"
    suspend fun clear()
}

/**
 * Jetpack DataStore Preferences implementation of [LocalePreferencesStore].
 */
class DataStoreLocalePreferences(
    private val dataStore: DataStore<Preferences>,
) : LocalePreferencesStore {

    override val isArabic: Flow<Boolean> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_IS_ARABIC] ?: false }

    override suspend fun setArabic(arabic: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_IS_ARABIC] = arabic
        }
    }

    override suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_IS_ARABIC)
        }
    }

    companion object {
        val KEY_IS_ARABIC = booleanPreferencesKey("is_arabic")
    }
}

/**
 * Abstraction for persisted recommended-update banner dismissal state.
 * Shares the app's existing Preferences DataStore instance so no duplicate store is created.
 */
interface UpdateBannerPreferencesStore {
    val dismissedRecommendedCode: Flow<Int?>
    suspend fun dismissRecommendedCode(code: Int)
    suspend fun clear() {}
}

/**
 * Jetpack DataStore Preferences implementation of [UpdateBannerPreferencesStore].
 */
class DataStoreUpdateBannerPreferences(
    private val dataStore: DataStore<Preferences>,
) : UpdateBannerPreferencesStore {

    override val dismissedRecommendedCode: Flow<Int?> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_DISMISSED_RECOMMENDED_CODE] }

    override suspend fun dismissRecommendedCode(code: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_DISMISSED_RECOMMENDED_CODE] = code
        }
    }

    override suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_DISMISSED_RECOMMENDED_CODE)
        }
    }

    companion object {
        val KEY_DISMISSED_RECOMMENDED_CODE = intPreferencesKey("dismissed_recommended_code")
    }
}

/**
 * Local-only app lock PIN store (`#2893` / prototype `gpin`).
 * Stores only a salted SHA-256 digest of a 4-digit PIN (never plaintext); cleared on sign-out.
 */
interface AppLockPreferencesStore {
    val isLockEnabled: Flow<Boolean>
    suspend fun setPin(pin: String)
    suspend fun verifyPin(pin: String): Boolean
    suspend fun disableLock()
}

class DataStoreAppLockPreferences(
    private val dataStore: DataStore<Preferences>,
) : AppLockPreferencesStore {

    override val isLockEnabled: Flow<Boolean> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> !prefs[KEY_PIN_HASH].isNullOrBlank() }

    override suspend fun setPin(pin: String) {
        val digest = hashPin(pin)
        dataStore.edit { prefs ->
            prefs[KEY_PIN_HASH] = digest
        }
    }

    override suspend fun verifyPin(pin: String): Boolean {
        val saved = dataStore.data
            .catch { cause ->
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .map { prefs -> prefs[KEY_PIN_HASH] }
            .first()
        if (saved.isNullOrBlank()) return true
        return saved == hashPin(pin)
    }

    override suspend fun disableLock() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_PIN_HASH)
        }
    }

    companion object {
        val KEY_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        private const val PIN_SALT = "space.thefive.hr.lock.v1"

        fun hashPin(pin: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val bytes = md.digest("$PIN_SALT:${pin.trim()}".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}

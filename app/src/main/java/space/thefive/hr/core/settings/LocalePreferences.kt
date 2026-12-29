package space.thefive.hr.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
 * Local-only app lock PIN, biometric, timeout, and shell UI preferences store.
 * Stores only a salted SHA-256 digest of a 4-digit PIN (never plaintext); cleared on sign-out.
 */
interface AppLockPreferencesStore {
    val isLockEnabled: Flow<Boolean>
    val biometricEnabled: Flow<Boolean> get() = flowOf(false)
    val autoLockMinutes: Flow<Int> get() = flowOf(0)
    val activeSpaceId: Flow<String> get() = flowOf("hr")
    val notifiedSoonProducts: Flow<Set<String>> get() = flowOf(emptySet())
    val profileAvatarColorIndex: Flow<Int> get() = flowOf(0)
    val homeShortcutsCsv: Flow<String?> get() = flowOf(null)
    val personalReminders: Flow<Set<String>> get() = flowOf(emptySet())
    suspend fun setPin(pin: String)
    suspend fun verifyPin(pin: String): Boolean
    suspend fun disableLock()
    suspend fun setBiometricEnabled(enabled: Boolean) {}
    suspend fun setAutoLockMinutes(minutes: Int) {}
    suspend fun setActiveSpaceId(spaceId: String) {}
    suspend fun markSoonNotified(productId: String) {}
    suspend fun setProfileAvatarColorIndex(index: Int) {}
    suspend fun setHomeShortcutsCsv(csv: String) {}
    suspend fun addPersonalReminder(encoded: String) {}
    suspend fun removePersonalReminder(encoded: String) {}
}

class DataStoreAppLockPreferences(
    private val dataStore: DataStore<Preferences>,
) : AppLockPreferencesStore {

    override val isLockEnabled: Flow<Boolean> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> !prefs[KEY_PIN_HASH].isNullOrBlank() }

    override val biometricEnabled: Flow<Boolean> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_BIOMETRIC_ENABLED] ?: false }

    override val autoLockMinutes: Flow<Int> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_AUTO_LOCK_MINUTES] ?: 0 }

    override val activeSpaceId: Flow<String> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_ACTIVE_SPACE_ID] ?: "hr" }

    override val notifiedSoonProducts: Flow<Set<String>> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_NOTIFIED_SOON] ?: emptySet() }

    override val profileAvatarColorIndex: Flow<Int> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_AVATAR_COLOR_INDEX] ?: 0 }

    override val homeShortcutsCsv: Flow<String?> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_HOME_SHORTCUTS_CSV] }

    override val personalReminders: Flow<Set<String>> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs[KEY_PERSONAL_REMINDERS] ?: emptySet() }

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
            prefs.remove(KEY_BIOMETRIC_ENABLED)
            prefs.remove(KEY_AUTO_LOCK_MINUTES)
        }
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_BIOMETRIC_ENABLED] = enabled
        }
    }

    override suspend fun setAutoLockMinutes(minutes: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_LOCK_MINUTES] = minutes.coerceIn(0, 60)
        }
    }

    override suspend fun setActiveSpaceId(spaceId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_SPACE_ID] = spaceId
        }
    }

    override suspend fun markSoonNotified(productId: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_NOTIFIED_SOON] ?: emptySet()
            prefs[KEY_NOTIFIED_SOON] = current + productId
        }
    }

    override suspend fun setProfileAvatarColorIndex(index: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_AVATAR_COLOR_INDEX] = index.coerceIn(0, 5)
        }
    }

    override suspend fun setHomeShortcutsCsv(csv: String) {
        dataStore.edit { prefs ->
            prefs[KEY_HOME_SHORTCUTS_CSV] = csv
        }
    }

    override suspend fun addPersonalReminder(encoded: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_PERSONAL_REMINDERS] ?: emptySet()
            prefs[KEY_PERSONAL_REMINDERS] = current + encoded
        }
    }

    override suspend fun removePersonalReminder(encoded: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_PERSONAL_REMINDERS] ?: emptySet()
            prefs[KEY_PERSONAL_REMINDERS] = current - encoded
        }
    }

    companion object {
        val KEY_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("app_lock_biometric")
        val KEY_AUTO_LOCK_MINUTES = intPreferencesKey("app_lock_timeout_minutes")
        val KEY_ACTIVE_SPACE_ID = stringPreferencesKey("active_space_id")
        val KEY_NOTIFIED_SOON = stringSetPreferencesKey("notified_soon_products")
        val KEY_AVATAR_COLOR_INDEX = intPreferencesKey("profile_avatar_color_index")
        val KEY_HOME_SHORTCUTS_CSV = stringPreferencesKey("home_shortcuts_csv")
        val KEY_PERSONAL_REMINDERS = stringSetPreferencesKey("personal_reminders_v1")
        private const val PIN_SALT = "space.thefive.hr.lock.v1"

        fun hashPin(pin: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val bytes = md.digest("$PIN_SALT:${pin.trim()}".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}

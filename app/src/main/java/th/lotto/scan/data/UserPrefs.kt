package th.lotto.scan.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * SHARED CONTRACT - small persisted user settings (androidx.datastore preferences). FINAL interface.
 * All suspend functions are main-safe.
 */
interface UserPrefs {
    /** 6-digit numbers the user saved ("เลขของฉัน") to re-check each draw; most recently added first. */
    val savedNumbers: Flow<List<String>>

    /** Adds [number] (6 digits) to the front of [savedNumbers]; no-op if already present. Keeps at most 50. */
    suspend fun addSavedNumber(number: String)

    suspend fun removeSavedNumber(number: String)

    /** How many past draws the statistics tab uses (default [DEFAULT_STATS_DRAW_COUNT]). */
    val statsDrawCount: Flow<Int>

    suspend fun setStatsDrawCount(count: Int)

    companion object {
        const val DEFAULT_STATS_DRAW_COUNT: Int = 24
        const val MAX_SAVED_NUMBERS: Int = 50
    }
}

/** One DataStore per process: the delegate caches the instance per application context. */
private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

private val KEY_SAVED_NUMBERS = stringPreferencesKey("saved_numbers")
private val KEY_STATS_DRAW_COUNT = intPreferencesKey("stats_draw_count")

private const val MIN_STATS_DRAW_COUNT = 1
private const val MAX_STATS_DRAW_COUNT = 240

/** [UserPrefs] on a preferences DataStore named "user_prefs". */
class DataStoreUserPrefs(private val context: Context) : UserPrefs {

    private val store: DataStore<Preferences>
        get() = context.applicationContext.userPrefsDataStore

    /** Preferences, falling back to empty ones when the file cannot be read. */
    private val preferences: Flow<Preferences>
        get() = store.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    override val savedNumbers: Flow<List<String>>
        get() = preferences.map { decodeNumbers(it[KEY_SAVED_NUMBERS]) }.distinctUntilChanged()

    override suspend fun addSavedNumber(number: String) {
        if (!isTicketNumber(number)) return
        update { prefs ->
            val current = decodeNumbers(prefs[KEY_SAVED_NUMBERS])
            if (number !in current) {
                prefs[KEY_SAVED_NUMBERS] =
                    (listOf(number) + current).take(UserPrefs.MAX_SAVED_NUMBERS).joinToString(SEPARATOR)
            }
        }
    }

    override suspend fun removeSavedNumber(number: String) {
        update { prefs ->
            val current = decodeNumbers(prefs[KEY_SAVED_NUMBERS])
            if (number in current) {
                prefs[KEY_SAVED_NUMBERS] = current.filter { it != number }.joinToString(SEPARATOR)
            }
        }
    }

    override val statsDrawCount: Flow<Int>
        get() = preferences.map { prefs ->
            (prefs[KEY_STATS_DRAW_COUNT] ?: UserPrefs.DEFAULT_STATS_DRAW_COUNT)
                .coerceIn(MIN_STATS_DRAW_COUNT, MAX_STATS_DRAW_COUNT)
        }.distinctUntilChanged()

    override suspend fun setStatsDrawCount(count: Int) {
        update { prefs ->
            prefs[KEY_STATS_DRAW_COUNT] = count.coerceIn(MIN_STATS_DRAW_COUNT, MAX_STATS_DRAW_COUNT)
        }
    }

    /** A failed write only loses a convenience setting, so it is swallowed rather than crashing the caller. */
    private suspend fun update(transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        try {
            store.edit { transform(it) }
        } catch (ignored: IOException) {
            // Disk full / unreadable file: keep the in-memory behaviour, nothing else to do.
        }
    }

    private fun decodeNumbers(raw: String?): List<String> =
        raw.orEmpty().split(SEPARATOR).filter { isTicketNumber(it) }.distinct()

    private fun isTicketNumber(text: String): Boolean = text.length == 6 && text.all { it in '0'..'9' }

    private companion object {
        const val SEPARATOR: String = ","
    }
}

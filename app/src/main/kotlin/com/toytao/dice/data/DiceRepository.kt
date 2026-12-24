package com.toytao.dice.data

import com.toytao.dice.core.DicePool
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Stores the roll history, the saved presets and the last used pool as JSON files in [directory].
 * Unreadable or corrupt files are treated as missing so a bad file can never crash the app.
 */
class DiceRepository(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }
    private val mutex = Mutex()

    suspend fun loadHistory(): List<HistoryEntry> =
        read(HISTORY_FILE, ListSerializer(HistoryEntry.serializer()))?.take(MAX_HISTORY) ?: emptyList()

    suspend fun saveHistory(entries: List<HistoryEntry>) =
        write(HISTORY_FILE, ListSerializer(HistoryEntry.serializer()), entries.take(MAX_HISTORY))

    suspend fun loadPresets(): List<SavedPreset> =
        read(PRESETS_FILE, ListSerializer(SavedPreset.serializer())) ?: emptyList()

    suspend fun savePresets(presets: List<SavedPreset>) =
        write(PRESETS_FILE, ListSerializer(SavedPreset.serializer()), presets)

    /** The pool and game that were on the roll screen last time, or null when nothing was saved. */
    suspend fun loadLastSession(): LastSession? =
        read(LAST_POOL_FILE, LastSession.serializer())
            // Files written by earlier versions hold the bare pool.
            ?: read(LAST_POOL_FILE, DicePool.serializer())?.let { LastSession(it) }

    suspend fun saveLastSession(session: LastSession) =
        write(LAST_POOL_FILE, LastSession.serializer(), session)

    // The lock is taken before switching dispatcher: callers start on the main thread and the
    // mutex is fair, so files are written in the order the saves were requested.
    private suspend fun <T> read(name: String, serializer: KSerializer<T>): T? =
        mutex.withLock {
            withContext(ioDispatcher) {
                val file = File(directory, name)
                if (!file.isFile) return@withContext null
                try {
                    json.decodeFromString(serializer, file.readText(Charsets.UTF_8))
                } catch (e: IOException) {
                    null
                } catch (e: IllegalArgumentException) {
                    // SerializationException and the models' own require() checks both land here.
                    null
                }
            }
        }

    private suspend fun <T> write(name: String, serializer: KSerializer<T>, value: T) {
        mutex.withLock {
            withContext(ioDispatcher) {
                try {
                    directory.mkdirs()
                    val target = File(directory, name)
                    val temp = File(directory, "$name.tmp")
                    FileOutputStream(temp).use { out ->
                        out.write(json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8))
                        // On disk before the rename: without this a power cut shortly after the
                        // rename can leave an empty file under the real name.
                        out.fd.sync()
                    }
                    if (!temp.renameTo(target)) {
                        target.delete()
                        if (!temp.renameTo(target)) temp.delete()
                    }
                } catch (e: IOException) {
                    // Persistence is best effort: the in-memory state stays correct.
                }
            }
        }
    }

    companion object {
        const val MAX_HISTORY = 200
        private const val HISTORY_FILE = "history.json"
        private const val PRESETS_FILE = "presets.json"
        private const val LAST_POOL_FILE = "last_pool.json"
    }
}

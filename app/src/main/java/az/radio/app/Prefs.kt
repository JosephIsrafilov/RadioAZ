package az.radio.app

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.ds by preferencesDataStore(name = "radio_prefs")

/** Избранное, недавние станции, качество и позиции подкастов на диске. */
object Prefs {
    private val KEY_LAST = stringPreferencesKey("last_station")
    private val KEY_FAVS = stringSetPreferencesKey("favs")
    private val KEY_QUALITY = stringPreferencesKey("quality")
    private val KEY_RECENT = stringPreferencesKey("recent_stations")
    private val KEY_PODCAST_SPEED = floatPreferencesKey("podcast_speed")
    private val KEY_PODCAST_POS = stringSetPreferencesKey("podcast_positions")

    suspend fun lastStation(ctx: Context): String? =
        ctx.ds.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }.map { it[KEY_LAST] }.first()

    suspend fun saveLast(ctx: Context, id: String) {
        ctx.ds.edit { it[KEY_LAST] = id }
    }

    suspend fun favs(ctx: Context): Set<String> =
        ctx.ds.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }.map { it[KEY_FAVS] ?: emptySet() }.first()

    suspend fun saveFavs(ctx: Context, ids: Set<String>) {
        ctx.ds.edit { it[KEY_FAVS] = ids }
    }

    suspend fun quality(ctx: Context): String? =
        ctx.ds.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }.map { it[KEY_QUALITY] }.first()

    suspend fun saveQuality(ctx: Context, q: String) {
        ctx.ds.edit { it[KEY_QUALITY] = q }
    }

    suspend fun recent(ctx: Context): List<String> =
        ctx.ds.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }.map { prefs ->
            prefs[KEY_RECENT].orEmpty().split(",").filter { it.isNotBlank() }
        }.first()

    suspend fun saveRecent(ctx: Context, ids: List<String>) {
        ctx.ds.edit { it[KEY_RECENT] = ids.take(6).joinToString(",") }
    }

    suspend fun podcastSpeed(ctx: Context): Float =
        ctx.ds.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }.map { it[KEY_PODCAST_SPEED] ?: 1.0f }.first()

    suspend fun savePodcastSpeed(ctx: Context, speed: Float) {
        ctx.ds.edit { it[KEY_PODCAST_SPEED] = speed }
    }

    suspend fun podcastPositions(ctx: Context): Map<String, Long> =
        ctx.ds.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }.map { prefs ->
            (prefs[KEY_PODCAST_POS] ?: emptySet()).mapNotNull { entry ->
                val idx = entry.lastIndexOf('=')
                if (idx <= 0) return@mapNotNull null
                val key = entry.substring(0, idx)
                val value = entry.substring(idx + 1).toLongOrNull() ?: return@mapNotNull null
                key to value
            }.toMap()
        }.first()

    suspend fun savePodcastPositions(ctx: Context, positions: Map<String, Long>) {
        val encoded = positions.entries.toList().takeLast(30).map { "${it.key}=${it.value}" }.toSet()
        ctx.ds.edit { it[KEY_PODCAST_POS] = encoded }
    }
}

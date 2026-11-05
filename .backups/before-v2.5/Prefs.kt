package az.radio.app

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.ds by preferencesDataStore(name = "radio_prefs")

/** Избранное + последняя станция на диске. */
object Prefs {
    private val KEY_LAST = stringPreferencesKey("last_station")
    private val KEY_FAVS = stringSetPreferencesKey("favs")
    private val KEY_QUALITY = stringPreferencesKey("quality")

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
}

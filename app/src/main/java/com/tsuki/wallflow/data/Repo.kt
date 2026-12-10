package com.tsuki.wallflow.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val Context.dataStore by preferencesDataStore("settings")

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: Long = 0xFF7C4DFF,
    val gridColumns: Int = 2,
    val animations: Boolean = true,
    val defaultSpeed: Float = 1f,
    val defaultVolume: Float = 0f,
    val batterySaver: Boolean = false,
    val frameLimit: Int = 0,
    val quality: Int = 2,
    val pauseOnScreenOff: Boolean = true,
    val renderScale: Float = 1f
)

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val accent = longPreferencesKey("accent")
        val grid = intPreferencesKey("grid")
        val anim = booleanPreferencesKey("anim")
        val speed = floatPreferencesKey("speed")
        val volume = floatPreferencesKey("volume")
        val battery = booleanPreferencesKey("battery")
        val frameLimit = intPreferencesKey("frameLimit")
        val quality = intPreferencesKey("quality")
        val pauseOff = booleanPreferencesKey("pauseOff")
        val renderScale = floatPreferencesKey("renderScale")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings: StateFlow<AppSettings> = context.dataStore.data.map { p: Preferences ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(p[K.theme] ?: "DARK") }.getOrDefault(ThemeMode.DARK),
            accent = p[K.accent] ?: 0xFF7C4DFF,
            gridColumns = p[K.grid] ?: 2,
            animations = p[K.anim] ?: true,
            defaultSpeed = p[K.speed] ?: 1f,
            defaultVolume = p[K.volume] ?: 0f,
            batterySaver = p[K.battery] ?: false,
            frameLimit = p[K.frameLimit] ?: 0,
            quality = p[K.quality] ?: 2,
            pauseOnScreenOff = p[K.pauseOff] ?: true,
            renderScale = p[K.renderScale] ?: 1f
        )
    }.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    fun setTheme(mode: ThemeMode) = write { it[K.theme] = mode.name }
    fun setAccent(color: Long) = write { it[K.accent] = color }
    fun setGrid(columns: Int) = write { it[K.grid] = columns }
    fun setAnimations(on: Boolean) = write { it[K.anim] = on }
    fun setDefaultSpeed(v: Float) = write { it[K.speed] = v }
    fun setDefaultVolume(v: Float) = write { it[K.volume] = v }
    fun setBatterySaver(on: Boolean) = write { it[K.battery] = on }
    fun setFrameLimit(fps: Int) = write { it[K.frameLimit] = fps }
    fun setQuality(q: Int) = write { it[K.quality] = q }
    fun setPauseOnScreenOff(on: Boolean) = write { it[K.pauseOff] = on }
    fun setRenderScale(scale: Float) = write { it[K.renderScale] = scale }

    private fun write(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        scope.launch { context.dataStore.edit { block(it) } }
    }
}

class WallpaperRepository(
    private val dao: WallpaperDao,
    val importer: ImportManager
) {
    val all: Flow<List<Wallpaper>> = dao.observeAll().map { list -> list.map { it.toModel() } }
    val favorites: Flow<List<Wallpaper>> = dao.observeFavorites().map { list -> list.map { it.toModel() } }

    fun observe(id: Long): Flow<Wallpaper?> = dao.observe(id).map { it?.toModel() }

    suspend fun get(id: Long): Wallpaper? = dao.get(id)?.toModel()

    suspend fun seedBuiltIns(items: List<WallpaperEntity>) {
        if (dao.count() > 0) return
        dao.insertAll(items)
    }

    suspend fun toggleFavorite(id: Long, fav: Boolean) = dao.setFavorite(id, fav)
    suspend fun rename(id: Long, title: String) = dao.rename(id, title)
    suspend fun setCategory(id: Long, category: String, tags: List<String>) = dao.setCategory(id, category, tags.joinToString(","))
    suspend fun saveConfig(id: Long, config: WallpaperConfig) = dao.setConfig(id, config.toJson())
    suspend fun markUsed(id: Long) = dao.markUsed(id, System.currentTimeMillis())

    /** Removes the library entry; the copied file is deleted only when [deleteFile] is true. */
    suspend fun remove(item: Wallpaper, deleteFile: Boolean) {
        dao.delete(item.id)
        if (deleteFile) item.filePath?.let { runCatching { java.io.File(it).delete() } }
    }
}

class PlaylistRepository(private val dao: PlaylistDao) {
    val playlists: Flow<List<PlaylistEntity>> = dao.observeAll()
    fun items(playlistId: Long): Flow<List<PlaylistItemEntity>> = dao.observeItems(playlistId)
    suspend fun create(name: String): Long = dao.insert(PlaylistEntity(name = name))
    suspend fun rename(id: Long, name: String) = dao.rename(id, name)
    suspend fun update(id: Long, minutes: Int, random: Boolean, enabled: Boolean) = dao.update(id, minutes, random, enabled)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun add(playlistId: Long, wallpaperId: Long) {
        val existing = dao.items(playlistId)
        dao.addItem(PlaylistItemEntity(playlistId, wallpaperId, existing.size))
    }
    suspend fun remove(playlistId: Long, wallpaperId: Long) = dao.removeItem(playlistId, wallpaperId)
    suspend fun reorder(playlistId: Long, ordered: List<Long>) = dao.reorder(playlistId, ordered)
    suspend fun enabled(): List<PlaylistEntity> = dao.enabled()
    suspend fun itemsOf(playlistId: Long): List<PlaylistItemEntity> = dao.items(playlistId)
}

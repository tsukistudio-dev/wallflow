package com.tsuki.wallflow.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tsuki.wallflow.data.ActiveWallpaperStore
import com.tsuki.wallflow.data.AppDatabase
import com.tsuki.wallflow.data.AppSettings
import com.tsuki.wallflow.data.ImportManager
import com.tsuki.wallflow.data.ImportOutcome
import com.tsuki.wallflow.data.PlaylistEntity
import com.tsuki.wallflow.data.PlaylistRepository
import com.tsuki.wallflow.data.SettingsRepository
import com.tsuki.wallflow.data.Wallpaper
import com.tsuki.wallflow.data.WallpaperConfig
import com.tsuki.wallflow.data.WallpaperRepository
import com.tsuki.wallflow.data.EnginePrefs
import com.tsuki.wallflow.data.EnginePrefsStore
import com.tsuki.wallflow.data.ThemeMode
import com.tsuki.wallflow.wallpaper.ShaderCatalog
import com.tsuki.wallflow.wallpaper.WallpaperApplier
import com.tsuki.wallflow.wallpaper.WallpaperDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.get(app)
    private val importer = ImportManager(app, db.wallpapers())
    val wallpapers = WallpaperRepository(db.wallpapers(), importer)
    val playlists = PlaylistRepository(db.playlists())
    val settingsRepo = SettingsRepository(app)

    val settings: StateFlow<AppSettings> = settingsRepo.settings
    val all: StateFlow<List<Wallpaper>> = wallpapers.all.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val favorites: StateFlow<List<Wallpaper>> = wallpapers.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val playlistList: StateFlow<List<PlaylistEntity>> = playlists.playlists.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeId = MutableStateFlow(ActiveWallpaperStore.get(app)?.id ?: -1L)
    val message = MutableStateFlow<String?>(null)
    val importing = MutableStateFlow(false)

    init {
        viewModelScope.launch { wallpapers.seedBuiltIns(ShaderCatalog.seedEntities()) }
    }

    fun clearMessage() { message.value = null }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importing.value = true
        viewModelScope.launch {
            when (val result = importer.importUris(uris)) {
                is ImportOutcome.Added -> message.value = "Imported ${result.wallpapers.size} wallpaper(s)"
                is ImportOutcome.Partial -> message.value = "Imported ${result.wallpapers.size}, skipped ${result.skipped.size}"
                is ImportOutcome.Failed -> message.value = result.message
            }
            importing.value = false
        }
    }

    fun toggleFavorite(w: Wallpaper) = viewModelScope.launch { wallpapers.toggleFavorite(w.id, !w.favorite) }

    fun rename(w: Wallpaper, title: String) = viewModelScope.launch { wallpapers.rename(w.id, title) }

    fun remove(w: Wallpaper, deleteFile: Boolean) = viewModelScope.launch { wallpapers.remove(w, deleteFile) }

    fun saveConfig(w: Wallpaper, config: WallpaperConfig) = viewModelScope.launch {
        wallpapers.saveConfig(w.id, config)
        val active = ActiveWallpaperStore.get(getApplication())
        if (active?.id == w.id) ActiveWallpaperStore.setConfig(getApplication(), config)
    }

    fun apply(w: Wallpaper, destination: WallpaperDestination): ApplyUi {
        val ctx: Context = getApplication()
        val updated = w.copy(config = w.config)
        ActiveWallpaperStore.set(ctx, updated)
        viewModelScope.launch { wallpapers.markUsed(w.id) }
        activeId.value = w.id
        return if (w.type.isLive) {
            val result = WallpaperApplier.setLive(ctx, updated)
            if (result.ok && destination != WallpaperDestination.HOME) {
                val frame: Bitmap? = WallpaperApplier.stillFrame(updated)
                if (frame != null) {
                    WallpaperApplier.setStatic(ctx, frame, WallpaperDestination.LOCK)
                    ApplyUi(true, "Live on home screen, still frame on the lock screen")
                } else {
                    ApplyUi(true, "Live on home screen. Android does not allow a live lock screen on this device, so the lock screen keeps its own wallpaper.")
                }
            } else ApplyUi(result.ok, result.message)
        } else {
            val bitmap = WallpaperApplier.stillFrame(updated)
                ?: return ApplyUi(false, "Could not read this image")
            val result = WallpaperApplier.setStatic(ctx, bitmap, destination)
            ApplyUi(result.ok, result.message)
        }
    }

    fun createPlaylist(name: String) = viewModelScope.launch { playlists.create(name) }
    fun renamePlaylist(id: Long, name: String) = viewModelScope.launch { playlists.rename(id, name) }
    fun updatePlaylist(id: Long, minutes: Int, random: Boolean, enabled: Boolean) =
        viewModelScope.launch { playlists.update(id, minutes, random, enabled) }
    fun deletePlaylist(id: Long) = viewModelScope.launch { playlists.delete(id) }
    fun addToPlaylist(playlistId: Long, wallpaperId: Long) = viewModelScope.launch { playlists.add(playlistId, wallpaperId) }
    fun removeFromPlaylist(playlistId: Long, wallpaperId: Long) = viewModelScope.launch { playlists.remove(playlistId, wallpaperId) }
    fun reorderPlaylist(playlistId: Long, ordered: List<Long>) = viewModelScope.launch { playlists.reorder(playlistId, ordered) }

    fun setTheme(mode: ThemeMode) = settingsRepo.setTheme(mode)
    fun setAccent(color: Long) = settingsRepo.setAccent(color)
    fun setGrid(columns: Int) = settingsRepo.setGrid(columns)
    fun setAnimations(on: Boolean) = settingsRepo.setAnimations(on)
    fun setDefaultSpeed(v: Float) = settingsRepo.setDefaultSpeed(v)
    fun setDefaultVolume(v: Float) = settingsRepo.setDefaultVolume(v)
    fun setQuality(q: Int) = settingsRepo.setQuality(q)
    fun setRenderScale(scale: Float) = settingsRepo.setRenderScale(scale)
    fun setBatterySaver(on: Boolean) {
        settingsRepo.setBatterySaver(on)
        val s = settings.value
        EnginePrefsStore.save(getApplication(), EnginePrefs(s.frameLimit, on, s.pauseOnScreenOff))
    }
    fun setFrameLimit(fps: Int) {
        settingsRepo.setFrameLimit(fps)
        val s = settings.value
        EnginePrefsStore.save(getApplication(), EnginePrefs(fps, s.batterySaver, s.pauseOnScreenOff))
    }
    fun setPauseOnScreenOff(on: Boolean) {
        settingsRepo.setPauseOnScreenOff(on)
        val s = settings.value
        EnginePrefsStore.save(getApplication(), EnginePrefs(s.frameLimit, s.batterySaver, on))
    }
}

data class ApplyUi(val ok: Boolean, val message: String)

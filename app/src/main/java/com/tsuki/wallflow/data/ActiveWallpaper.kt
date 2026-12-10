package com.tsuki.wallflow.data

import android.content.Context

/**
 * The wallpaper the engine should render. Stored in SharedPreferences because the
 * wallpaper service must read it cheaply, possibly in a different process restart,
 * without waiting on DataStore or the database.
 */
object ActiveWallpaperStore {
    private const val PREFS = "active_wallpaper"
    private const val K_ID = "id"
    private const val K_TYPE = "type"
    private const val K_PATH = "path"
    private const val K_SHADER = "shader"
    private const val K_CONFIG = "config"
    private const val K_TITLE = "title"

    data class Active(
        val id: Long,
        val title: String,
        val type: WallpaperType,
        val filePath: String?,
        val shaderId: String?,
        val config: WallpaperConfig
    )

    private val listeners = mutableListOf<() -> Unit>()

    fun addListener(l: () -> Unit) { synchronized(listeners) { listeners += l } }
    fun removeListener(l: () -> Unit) { synchronized(listeners) { listeners -= l } }
    fun notifyChanged() { synchronized(listeners) { listeners.toList() }.forEach { runCatching { it() } } }

    fun set(context: Context, w: Wallpaper) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(K_ID, w.id).putString(K_TYPE, w.type.name)
            .putString(K_PATH, w.filePath).putString(K_SHADER, w.shaderId)
            .putString(K_CONFIG, w.config.toJson()).putString(K_TITLE, w.title)
            .apply()
        notifyChanged()
    }

    fun setConfig(context: Context, config: WallpaperConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(K_CONFIG, config.toJson()).apply()
        notifyChanged()
    }

    fun get(context: Context): Active? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val type = runCatching { WallpaperType.valueOf(p.getString(K_TYPE, null) ?: return null) }.getOrNull() ?: return null
        val path = p.getString(K_PATH, null)
        val shader = p.getString(K_SHADER, null)
        if (path == null && shader == null) return null
        if (path != null && !java.io.File(path).exists()) return null
        return Active(p.getLong(K_ID, 0L), p.getString(K_TITLE, "Wallpaper") ?: "Wallpaper", type, path, shader,
            WallpaperConfig.fromJson(p.getString(K_CONFIG, null)))
    }
}

fun ActiveWallpaperStore.enginePrefs(context: Context): Pair<Int, Boolean> {
    val p = EnginePrefsStore.load(context)
    return p.frameLimit to p.batterySaver
}

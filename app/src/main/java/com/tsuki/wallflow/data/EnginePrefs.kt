package com.tsuki.wallflow.data

import android.content.Context

/** Small mirror of the engine-relevant settings so the wallpaper service never blocks on DataStore. */
data class EnginePrefs(val frameLimit: Int, val batterySaver: Boolean, val pauseOnScreenOff: Boolean)

object EnginePrefsStore {
    private const val PREFS = "engine_prefs"
    fun save(context: Context, prefs: EnginePrefs) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("frameLimit", prefs.frameLimit)
            .putBoolean("battery", prefs.batterySaver)
            .putBoolean("pauseOff", prefs.pauseOnScreenOff)
            .apply()
    }
    fun load(context: Context): EnginePrefs {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return EnginePrefs(p.getInt("frameLimit", 0), p.getBoolean("battery", false), p.getBoolean("pauseOff", true))
    }
}

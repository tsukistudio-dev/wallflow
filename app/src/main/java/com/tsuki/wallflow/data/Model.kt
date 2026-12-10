package com.tsuki.wallflow.data

import org.json.JSONObject

enum class WallpaperType(val label: String) {
    IMAGE("Image"),
    GIF("GIF"),
    ANIMATED_WEBP("Animated WebP"),
    VIDEO("Video"),
    SHADER("Shader"),
    INTERACTIVE("Interactive");

    val isLive: Boolean get() = this != IMAGE
    val isVideo: Boolean get() = this == VIDEO
    val isGl: Boolean get() = this == VIDEO || this == SHADER || this == INTERACTIVE
}

enum class FitMode { FIT, CROP, STRETCH }

/** Per-wallpaper configuration. Persisted as JSON so new fields never break old rows. */
data class WallpaperConfig(
    val speed: Float = 1f,
    val volume: Float = 0f,
    val loop: Boolean = true,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val fit: FitMode = FitMode.CROP,
    val brightness: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val blur: Float = 0f,
    val quality: Int = 2,
    val animationSpeed: Float = 1f,
    val palette: Int = 0,
    val density: Float = 1f,
    val intensity: Float = 1f,
    val background: Int = 0xFF05060A.toInt(),
    val glow: Float = 1f,
    val touchEnabled: Boolean = true,
    val parallax: Float = 0.5f,
    val gyro: Boolean = true,
    val particles: Boolean = true,
    val sensitivity: Float = 1f
) {
    fun toJson(): String = JSONObject().apply {
        put("speed", speed.toDouble()); put("volume", volume.toDouble()); put("loop", loop)
        put("startMs", startMs); put("endMs", endMs); put("fit", fit.name)
        put("brightness", brightness.toDouble()); put("contrast", contrast.toDouble())
        put("saturation", saturation.toDouble()); put("blur", blur.toDouble())
        put("quality", quality); put("animationSpeed", animationSpeed.toDouble())
        put("palette", palette); put("density", density.toDouble()); put("intensity", intensity.toDouble())
        put("background", background); put("glow", glow.toDouble())
        put("touchEnabled", touchEnabled); put("parallax", parallax.toDouble())
        put("gyro", gyro); put("particles", particles); put("sensitivity", sensitivity.toDouble())
    }.toString()

    companion object {
        val DEFAULT = WallpaperConfig()
        fun fromJson(raw: String?): WallpaperConfig {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val o = JSONObject(raw)
                DEFAULT.copy(
                    speed = o.optDouble("speed", 1.0).toFloat(),
                    volume = o.optDouble("volume", 0.0).toFloat(),
                    loop = o.optBoolean("loop", true),
                    startMs = o.optLong("startMs", 0L),
                    endMs = o.optLong("endMs", 0L),
                    fit = runCatching { FitMode.valueOf(o.optString("fit", "CROP")) }.getOrDefault(FitMode.CROP),
                    brightness = o.optDouble("brightness", 1.0).toFloat(),
                    contrast = o.optDouble("contrast", 1.0).toFloat(),
                    saturation = o.optDouble("saturation", 1.0).toFloat(),
                    blur = o.optDouble("blur", 0.0).toFloat(),
                    quality = o.optInt("quality", 2),
                    animationSpeed = o.optDouble("animationSpeed", 1.0).toFloat(),
                    palette = o.optInt("palette", 0),
                    density = o.optDouble("density", 1.0).toFloat(),
                    intensity = o.optDouble("intensity", 1.0).toFloat(),
                    background = o.optInt("background", 0xFF05060A.toInt()),
                    glow = o.optDouble("glow", 1.0).toFloat(),
                    touchEnabled = o.optBoolean("touchEnabled", true),
                    parallax = o.optDouble("parallax", 0.5).toFloat(),
                    gyro = o.optBoolean("gyro", true),
                    particles = o.optBoolean("particles", true),
                    sensitivity = o.optDouble("sensitivity", 1.0).toFloat()
                )
            } catch (t: Throwable) { DEFAULT }
        }
    }
}

/** A wallpaper as the UI and the engine see it. Built-in shaders have no file. */
data class Wallpaper(
    val id: Long,
    val title: String,
    val type: WallpaperType,
    val filePath: String?,
    val shaderId: String?,
    val mime: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frameRate: Float,
    val codec: String?,
    val sizeBytes: Long,
    val category: String,
    val tags: List<String>,
    val favorite: Boolean,
    val importedAt: Long,
    val lastUsedAt: Long,
    val builtIn: Boolean,
    val config: WallpaperConfig
) {
    val resolutionLabel: String get() = if (width > 0 && height > 0) "${width}×${height}" else "—"
    val durationLabel: String
        get() = if (durationMs > 0) String.format("%.1fs", durationMs / 1000f) else "—"
}

object Categories {
    val ALL = listOf(
        "Featured", "Trending", "Recently added", "Video", "Anime", "Nature",
        "Space", "Abstract", "Cars", "Gaming", "Minimalist", "AMOLED", "Interactive"
    )
    val IMPORT_CATEGORIES = listOf("Anime", "Nature", "Space", "Abstract", "Cars", "Gaming", "Minimalist", "AMOLED", "Interactive")
}

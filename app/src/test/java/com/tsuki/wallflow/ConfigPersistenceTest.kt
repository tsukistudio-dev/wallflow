package com.tsuki.wallflow

import com.tsuki.wallflow.data.FitMode
import com.tsuki.wallflow.data.WallpaperConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigPersistenceTest {

    @Test fun roundTripsEveryField() {
        val config = WallpaperConfig(
            speed = 1.5f, volume = 0.4f, loop = false, startMs = 2000, endMs = 8000,
            fit = FitMode.STRETCH, brightness = 1.2f, contrast = 0.9f, saturation = 1.4f,
            blur = 0.3f, quality = 3, animationSpeed = 2f, palette = 4, density = 1.6f,
            intensity = 0.8f, background = 0xFF112233.toInt(), glow = 1.7f,
            touchEnabled = false, parallax = 0.9f, gyro = false, particles = false, sensitivity = 0.5f
        )
        val restored = WallpaperConfig.fromJson(config.toJson())
        assertEquals(config, restored)
    }

    @Test fun corruptJsonFallsBackToDefaults() {
        assertEquals(WallpaperConfig.DEFAULT, WallpaperConfig.fromJson("{not json"))
        assertEquals(WallpaperConfig.DEFAULT, WallpaperConfig.fromJson(null))
    }

    @Test fun missingKeysKeepDefaults() {
        val restored = WallpaperConfig.fromJson("{\"speed\":2.0}")
        assertEquals(2f, restored.speed, 0.001f)
        assertTrue(restored.loop)
        assertEquals(FitMode.CROP, restored.fit)
    }
}

package com.tsuki.wallflow.shot

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tsuki.wallflow.data.Wallpaper
import com.tsuki.wallflow.data.WallpaperConfig
import com.tsuki.wallflow.data.WallpaperType
import com.tsuki.wallflow.ui.screens.DiscoverScreen
import com.tsuki.wallflow.ui.screens.LibraryScreen
import com.tsuki.wallflow.ui.theme.WallFlowTheme
import com.tsuki.wallflow.wallpaper.ShaderThumbnail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @org.junit.Before fun noGl() { ShaderThumbnail.enabled = false }

    private val samples = listOf(
        Wallpaper(1, "Plasma Flow", WallpaperType.SHADER, null, "plasma", "", 0, 0, 0, 0f, null, 0, "Abstract", listOf("abstract"), false, 0, 0, true, WallpaperConfig(palette = 0)),
        Wallpaper(2, "Deep Starfield", WallpaperType.SHADER, null, "starfield", "", 0, 0, 0, 0f, null, 0, "Space", listOf("space"), true, 0, 0, true, WallpaperConfig(palette = 1)),
        Wallpaper(3, "Aurora Veil", WallpaperType.SHADER, null, "aurora", "", 0, 0, 0, 0f, null, 0, "Nature", listOf("nature"), false, 0, 0, true, WallpaperConfig(palette = 2)),
        Wallpaper(4, "AMOLED Dust", WallpaperType.INTERACTIVE, null, "amoled", "", 0, 0, 0, 0f, null, 0, "AMOLED", listOf("amoled"), false, 0, 0, true, WallpaperConfig(palette = 4)),
        Wallpaper(5, "Nebula Drift", WallpaperType.SHADER, null, "nebula", "", 0, 0, 0, 0f, null, 0, "Space", listOf("nebula"), false, 0, 0, true, WallpaperConfig(palette = 3)),
        Wallpaper(6, "Neon Grid", WallpaperType.INTERACTIVE, null, "grid", "", 0, 0, 0, 0f, null, 0, "Gaming", listOf("gaming"), false, 0, 0, true, WallpaperConfig(palette = 5))
    )

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val out = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(out, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun discover() {
        compose.activity.setContent {
            WallFlowTheme {
                DiscoverScreen(samples, activeId = 1, columns = 2, onOpen = {}, onFavorite = {})
            }
        }
        shot("01-discover")
    }

    @Test fun library() {
        compose.activity.setContent {
            WallFlowTheme {
                LibraryScreen(samples, activeId = 2, columns = 2, onOpen = {}, onFavorite = {}, onImport = {}, onImportFolder = {}, onImportZip = {})
            }
        }
        shot("02-library")
    }
}

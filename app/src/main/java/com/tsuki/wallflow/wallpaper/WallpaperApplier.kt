package com.tsuki.wallflow.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import com.tsuki.wallflow.data.Wallpaper
import com.tsuki.wallflow.data.WallpaperType
import java.io.File

enum class WallpaperDestination { HOME, LOCK, BOTH }

data class ApplyResult(val ok: Boolean, val message: String)

object WallpaperApplier {

    /** Live wallpapers go through the system's live wallpaper component (home screen). */
    fun setLive(context: Context, wallpaper: Wallpaper): ApplyResult {
        val manager = WallpaperManager.getInstance(context)
        if (!manager.isWallpaperSupported) return ApplyResult(false, "This device does not support setting wallpapers")
        val component = ComponentName(context, WallFlowWallpaperService::class.java)
        return try {
            val intent = android.content.Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ApplyResult(true, "Confirm the live wallpaper in the system screen that just opened")
        } catch (t: Throwable) {
            ApplyResult(false, "Could not open the system live wallpaper screen: ${t.message}")
        }
    }

    /** Static images can go to home, lock, or both, depending on what Android exposes. */
    fun setStatic(context: Context, bitmap: Bitmap, destination: WallpaperDestination): ApplyResult {
        val manager = WallpaperManager.getInstance(context)
        return try {
            when (destination) {
                WallpaperDestination.HOME -> manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                WallpaperDestination.LOCK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
                } else return ApplyResult(false, "Lock screen wallpapers need Android 7 or newer")
                WallpaperDestination.BOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                } else manager.setBitmap(bitmap)
            }
            ApplyResult(true, "Wallpaper set")
        } catch (t: Throwable) {
            ApplyResult(false, "Could not set wallpaper: ${t.message}")
        }
    }

    /** A still frame for the lock screen when the home screen runs a live wallpaper. */
    fun stillFrame(wallpaper: Wallpaper): Bitmap? = try {
        val path = wallpaper.filePath ?: return null
        when (wallpaper.type) {
            WallpaperType.VIDEO -> {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(path)
                val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                retriever.release()
                frame
            }
            WallpaperType.SHADER, WallpaperType.INTERACTIVE -> null
            else -> android.graphics.BitmapFactory.decodeFile(path)
        }
    } catch (t: Throwable) { null }

    fun lockScreenSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
}

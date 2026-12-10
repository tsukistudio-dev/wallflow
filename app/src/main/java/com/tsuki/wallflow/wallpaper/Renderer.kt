package com.tsuki.wallflow.wallpaper

/** Every rendering backend implements this; the wallpaper engine owns the lifecycle. */
interface WallpaperRenderer {
    fun onSizeChanged(width: Int, height: Int)
    fun start()
    fun stop()
    fun release()
    fun onTouch(x: Float, y: Float) {}
    fun onOffset(xOffset: Float, yOffset: Float) {}
    fun onConfigChanged() {}
}

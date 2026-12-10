package com.tsuki.wallflow.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Animatable2
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.SurfaceHolder
import com.tsuki.wallflow.data.FitMode
import com.tsuki.wallflow.data.WallpaperConfig
import java.io.File

/**
 * Static images, GIFs and animated WebP.
 *
 * Animated formats draw on the drawable's own frame callbacks (ImageDecoder drives
 * them at the file's real frame timing), so there is no fixed canvas timer and an
 * idle wallpaper costs nothing. Static images draw once per surface/config change.
 */
class CanvasRenderer(
    private val file: File,
    @Volatile private var config: WallpaperConfig,
    private val holder: SurfaceHolder
) : WallpaperRenderer {

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var bitmap: Bitmap? = null
    private var animated: AnimatedImageDrawable? = null
    private var width = 0
    private var height = 0
    private var running = false

    private val frameCallback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) { drawFrame() }
        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {}
        override fun unscheduleDrawable(who: Drawable, what: Runnable) {}
    }

    override fun onSizeChanged(w: Int, h: Int) {
        width = w
        height = h
        if (running && animated == null) drawFrame()
    }

    override fun start() {
        if (running) return
        load()
        running = true
        drawFrame()
    }

    private fun load() {
        runCatching {
            val source = ImageDecoder.createSource(file)
            val drawable = ImageDecoder.decodeDrawable(source)
            if (drawable is AnimatedImageDrawable) {
                drawable.repeatCount = if (config.loop) AnimatedImageDrawable.REPEAT_INFINITE else 0
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    drawable.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                        override fun onAnimationEnd(drawable: Drawable) {
                            if (config.loop) (drawable as? AnimatedImageDrawable)?.start()
                        }
                    })
                }
                drawable.callback = frameCallback
                drawable.start()
                animated = drawable
            } else {
                val bmp = ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
                bitmap = maybeBlur(bmp)
            }
        }.onFailure {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            if (bmp != null) bitmap = maybeBlur(bmp)
        }
    }

    private fun maybeBlur(bmp: Bitmap): Bitmap {
        if (config.blur <= 0.01f) return bmp
        val scale = (1f / (1f + config.blur * 12f)).coerceAtLeast(0.05f)
        val w = (bmp.width * scale).toInt().coerceAtLeast(1)
        val h = (bmp.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bmp, w, h, true)
    }

    private fun drawFrame() {
        if (!running) return
        val surface = holder.surface ?: return
        if (!surface.isValid) return
        var canvas: Canvas? = null
        try {
            canvas = holder.lockCanvas() ?: return
            canvas.drawColor(android.graphics.Color.BLACK)
            paint.colorFilter = colorFilter()
            val anim = animated
            val bmp = bitmap
            if (anim != null) {
                val iw = anim.intrinsicWidth.takeIf { it > 0 } ?: width
                val ih = anim.intrinsicHeight.takeIf { it > 0 } ?: height
                val dst = destination(iw, ih)
                anim.setBounds(dst.left.toInt(), dst.top.toInt(), dst.right.toInt(), dst.bottom.toInt())
                anim.setFilterBitmap(true)
                anim.colorFilter = paint.colorFilter
                anim.alpha = 255
                anim.draw(canvas)
            } else if (bmp != null) {
                canvas.drawBitmap(bmp, null, destination(bmp.width, bmp.height), paint)
            }
        } catch (t: Throwable) {
            // The surface can be torn down mid-frame; the engine rebuilds on the next surface event.
        } finally {
            if (canvas != null) runCatching { holder.unlockCanvasAndPost(canvas) }
        }
    }

    private fun destination(iw: Int, ih: Int): RectF {
        if (iw <= 0 || ih <= 0 || width <= 0 || height <= 0) return RectF(0f, 0f, width.toFloat(), height.toFloat())
        val imageAspect = iw.toFloat() / ih
        val screenAspect = width.toFloat() / height
        return when (config.fit) {
            FitMode.STRETCH -> RectF(0f, 0f, width.toFloat(), height.toFloat())
            FitMode.FIT -> if (imageAspect > screenAspect) {
                val h = width / imageAspect
                RectF(0f, (height - h) / 2f, width.toFloat(), (height + h) / 2f)
            } else {
                val w = height * imageAspect
                RectF((width - w) / 2f, 0f, (width + w) / 2f, height.toFloat())
            }
            FitMode.CROP -> if (imageAspect > screenAspect) {
                val w = height * imageAspect
                RectF((width - w) / 2f, 0f, (width + w) / 2f, height.toFloat())
            } else {
                val h = width / imageAspect
                RectF(0f, (height - h) / 2f, width.toFloat(), (height + h) / 2f)
            }
        }
    }

    private fun colorFilter(): ColorMatrixColorFilter {
        val b = config.brightness
        val c = config.contrast
        val matrix = ColorMatrix()
        matrix.setSaturation(config.saturation)
        matrix.postConcat(ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, (1f - c) * 127.5f,
            0f, c, 0f, 0f, (1f - c) * 127.5f,
            0f, 0f, c, 0f, (1f - c) * 127.5f,
            0f, 0f, 0f, 1f, 0f
        )))
        matrix.postConcat(ColorMatrix(floatArrayOf(
            b, 0f, 0f, 0f, 0f,
            0f, b, 0f, 0f, 0f,
            0f, 0f, b, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )))
        return ColorMatrixColorFilter(matrix)
    }

    override fun stop() {
        running = false
        animated?.let { runCatching { it.stop() } }
    }

    override fun release() {
        stop()
        animated?.callback = null
        animated = null
        bitmap?.recycle()
        bitmap = null
    }

    override fun onConfigChanged() {
        val wasRunning = running
        if (wasRunning) stop()
        animated?.callback = null
        animated = null
        bitmap?.recycle()
        bitmap = null
        if (wasRunning) { load(); running = true; drawFrame() }
    }
}

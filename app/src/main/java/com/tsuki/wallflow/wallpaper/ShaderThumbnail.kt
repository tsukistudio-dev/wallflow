package com.tsuki.wallflow.wallpaper

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import com.tsuki.wallflow.data.WallpaperConfig
import com.tsuki.wallflow.wallpaper.gl.GlUtil
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Renders one frame of a shader wallpaper into a real bitmap on an offscreen
 * EGL pbuffer, so shader cards show what the wallpaper actually looks like
 * instead of a gradient stand-in. Cached as a PNG per shader + palette.
 */
object ShaderThumbnail {

    /** Disabled by the screenshot harness, which runs without a real GL driver. */
    @Volatile var enabled: Boolean = true

    fun render(preset: ShaderPreset, config: WallpaperConfig, width: Int = 540, height: Int = 960, time: Float = 2.5f): Bitmap? {
        var display = EGL14.EGL_NO_DISPLAY
        var context = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        var program = 0
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
            val attribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) || num[0] == 0) return null
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            if (context == EGL14.EGL_NO_CONTEXT) return null
            surface = EGL14.eglCreatePbufferSurface(display, configs[0],
                intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE), 0)
            if (surface == EGL14.EGL_NO_SURFACE) return null
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null

            program = GlUtil.program(
                "attribute vec4 aPosition;\nvoid main() { gl_Position = aPosition; }",
                preset.fragment
            )
            if (program == 0) return null
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            val buffer = ByteBuffer.allocateDirect(GlUtil.QUAD.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            buffer.put(GlUtil.QUAD).position(0)
            val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
            GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, buffer)
            GLES20.glEnableVertexAttribArray(aPosition)
            val palette = GlShaderRenderer.palettes[config.palette.coerceIn(0, GlShaderRenderer.palettes.lastIndex)]
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uResolution"), width.toFloat(), height.toFloat())
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uTime"), time)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uTouch"), 0.5f, 0.5f)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uGyro"), 0f, 0f)
            GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uPaletteA"), palette[0], palette[1], palette[2])
            GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uPaletteB"), palette[3], palette[4], palette[5])
            val bg = config.background
            GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uBg"),
                ((bg shr 16) and 0xFF) / 255f, ((bg shr 8) and 0xFF) / 255f, (bg and 0xFF) / 255f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uDensity"), config.density)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uIntensity"), config.intensity)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uGlow"), config.glow)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uParticles"), if (config.particles) 1f else 0f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            pixels.rewind()
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(pixels)
            val flipped = flipVertically(bitmap)
            // A GL context that is not really there returns zeros. Never cache a blank frame.
            if (isBlank(flipped)) { flipped.recycle(); return null }
            flipped
        } catch (t: Throwable) {
            null
        } finally {
            if (program != 0) GLES20.glDeleteProgram(program)
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }

    /** True when the frame carries no visible content, e.g. a headless GL context that returned zeros. */
    private fun isBlank(bitmap: Bitmap): Boolean {
        var lit = 0
        var sampled = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val c = bitmap.getPixel(x, y)
                val luma = ((c shr 16 and 0xFF) * 0.2126f + (c shr 8 and 0xFF) * 0.7152f + (c and 0xFF) * 0.0722f)
                if (luma > 16f) lit++
                sampled++
                x += 16
            }
            y += 16
        }
        return sampled == 0 || lit * 1000 / sampled < 2
    }

    /** glReadPixels returns bottom-up rows. */
    private fun flipVertically(source: Bitmap): Bitmap {
        val matrix = android.graphics.Matrix().apply { postScale(1f, -1f) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, false)
    }

    /** Cached thumbnail file for a shader wallpaper, generated on first use. */
    fun cachedFile(dir: File, shaderId: String, config: WallpaperConfig): File? {
        if (!enabled) return null
        val key = "$shaderId-${config.palette}-${config.background}-${(config.density * 10).toInt()}-${(config.intensity * 10).toInt()}-${(config.glow * 10).toInt()}"
        val file = File(dir, "$key.png")
        if (file.exists() && file.length() > 0) return file
        val preset = ShaderCatalog.byId(shaderId) ?: return null
        val bitmap = render(preset, config) ?: return null
        dir.mkdirs()
        return try {
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 92, it) }
            file
        } catch (t: Throwable) { null } finally { bitmap.recycle() }
    }
}

package com.tsuki.wallflow.wallpaper

import android.opengl.GLES20
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import com.tsuki.wallflow.data.WallpaperConfig
import com.tsuki.wallflow.wallpaper.gl.EglCore
import com.tsuki.wallflow.wallpaper.gl.GlUtil
import java.nio.FloatBuffer

/** Procedural (shader) wallpapers: a fragment shader drawn every frame with animation uniforms. */
class GlShaderRenderer(
    private val fragmentShader: String,
    @Volatile private var config: WallpaperConfig,
    private val holder: SurfaceHolder,
    private val frameLimit: Int = 0
) : WallpaperRenderer {

    private val egl = EglCore()
    private val handler = Handler(Looper.getMainLooper())
    private var program = 0
    private var quad: FloatBuffer? = null
    private var running = false
    private var width = 0
    private var height = 0
    private var startNanos = 0L
    private var touchX = 0.5f
    private var touchY = 0.5f
    private var gyroX = 0f
    private var gyroY = 0f

    private val vertexShader = """
        attribute vec4 aPosition;
        void main() { gl_Position = aPosition; }
    """.trimIndent()

    private val frameRunnable = object : Runnable {
        override fun run() {
            drawFrame()
            if (running) handler.postDelayed(this, frameDelay())
        }
    }

    private fun frameDelay(): Long = when {
        frameLimit in 15..240 -> (1000L / frameLimit)
        else -> 16L
    }

    override fun onSizeChanged(w: Int, h: Int) { width = w; height = h; GLES20.glViewport(0, 0, w, h) }

    override fun start() {
        if (running) return
        val surface = holder.surface ?: return
        if (!egl.init(surface, width.coerceAtLeast(1), height.coerceAtLeast(1))) return
        program = GlUtil.program(vertexShader, fragmentShader)
        if (program == 0) { egl.release(); return }
        quad = GlUtil.QUAD.toBuffer()
        startNanos = System.nanoTime()
        running = true
        handler.post(frameRunnable)
    }

    private fun drawFrame() {
        if (!running || !egl.isValid) return
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        quad?.let {
            it.position(0)
            GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, it)
            GLES20.glEnableVertexAttribArray(aPosition)
        }
        val t = (System.nanoTime() - startNanos) / 1_000_000_000f
        val palette = palettes[config.palette.coerceIn(0, palettes.lastIndex)]
        GLES20.glUniform2f(u("uResolution"), width.toFloat(), height.toFloat())
        GLES20.glUniform1f(u("uTime"), t * config.animationSpeed.coerceIn(0.05f, 5f))
        GLES20.glUniform2f(u("uTouch"), touchX, touchY)
        GLES20.glUniform2f(u("uGyro"), gyroX * config.parallax, gyroY * config.parallax)
        GLES20.glUniform3f(u("uPaletteA"), palette[0], palette[1], palette[2])
        GLES20.glUniform3f(u("uPaletteB"), palette[3], palette[4], palette[5])
        val bg = config.background
        GLES20.glUniform3f(u("uBg"), ((bg shr 16) and 0xFF) / 255f, ((bg shr 8) and 0xFF) / 255f, (bg and 0xFF) / 255f)
        GLES20.glUniform1f(u("uDensity"), config.density)
        GLES20.glUniform1f(u("uIntensity"), config.intensity)
        GLES20.glUniform1f(u("uGlow"), config.glow)
        GLES20.glUniform1f(u("uParticles"), if (config.particles) 1f else 0f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        egl.swapBuffers()
    }

    private fun u(name: String): Int = GLES20.glGetUniformLocation(program, name)

    override fun stop() {
        running = false
        handler.removeCallbacks(frameRunnable)
        if (program != 0) { GLES20.glDeleteProgram(program); program = 0 }
        egl.release()
    }

    override fun release() = stop()

    override fun onTouch(x: Float, y: Float) { touchX = x; touchY = y }

    override fun onOffset(xOffset: Float, yOffset: Float) {
        if (config.gyro) { gyroX = xOffset; gyroY = yOffset }
    }

    companion object {
        /** Palette pairs (A rgb + B rgb) used by the shader presets. */
        val palettes: List<FloatArray> = listOf(
            floatArrayOf(0.49f, 0.30f, 1f, 0f, 0.90f, 1f),
            floatArrayOf(0.10f, 0.45f, 1f, 0.65f, 0.20f, 0.95f),
            floatArrayOf(0.20f, 1f, 0.72f, 0.05f, 0.35f, 0.95f),
            floatArrayOf(1f, 0.35f, 0.25f, 1f, 0.85f, 0.20f),
            floatArrayOf(0.85f, 0.85f, 0.95f, 0.35f, 0.40f, 0.60f),
            floatArrayOf(0f, 0.90f, 1f, 1f, 0.20f, 0.75f)
        )
    }
}

private fun FloatArray.toBuffer(): FloatBuffer =
    java.nio.ByteBuffer.allocateDirect(size * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(this@toBuffer); position(0)
    }

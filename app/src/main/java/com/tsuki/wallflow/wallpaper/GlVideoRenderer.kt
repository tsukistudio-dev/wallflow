package com.tsuki.wallflow.wallpaper

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.tsuki.wallflow.data.FitMode
import com.tsuki.wallflow.data.WallpaperConfig
import com.tsuki.wallflow.wallpaper.gl.EglCore
import com.tsuki.wallflow.wallpaper.gl.GlUtil
import java.io.File

/**
 * Video wallpapers: ExoPlayer decodes into a SurfaceTexture, and the texture is
 * drawn through a fragment shader that applies fit mode, brightness, contrast,
 * saturation and blur. Frames are drawn only when a new decoded frame arrives,
 * so an invisible or paused wallpaper costs nothing.
 */
class GlVideoRenderer(
    private val context: Context,
    private val file: File,
    @Volatile private var config: WallpaperConfig,
    private val holder: SurfaceHolder
) : WallpaperRenderer {

    private val egl = EglCore()
    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var surfaceTexture: SurfaceTexture? = null
    private var textureId = 0
    private var program = 0
    private var quadBuffer: java.nio.FloatBuffer? = null
    private var uvBuffer: java.nio.FloatBuffer? = null
    private var texMatrix = FloatArray(16)
    private var frameAvailable = false
    private var running = false
    private var width = 0
    private var height = 0
    private var videoAspect = 1f
    private var touchX = 0.5f
    private var touchY = 0.5f

    private var uTexMatrix = 0
    private var uVideoAspect = 0
    private var uScreenAspect = 0
    private var uFit = 0
    private var uBrightness = 0
    private var uContrast = 0
    private var uSaturation = 0
    private var uBlur = 0
    private var uTouch = 0
    private var aPosition = 0
    private var aTexCoord = 0

    private val vertexShader = """
        uniform mat4 uTexMatrix;
        attribute vec4 aPosition;
        attribute vec4 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vTexCoord = (uTexMatrix * aTexCoord).xy;
        }
    """.trimIndent()

    private val fragmentShader = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        uniform samplerExternalOES sTexture;
        uniform float uVideoAspect;
        uniform float uScreenAspect;
        uniform float uFit;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uBlur;
        uniform vec2 uTouch;
        varying vec2 vTexCoord;

        vec2 mapUv(vec2 uv) {
            if (uFit < 0.5) {
                // fit: letterbox
                if (uScreenAspect > uVideoAspect) {
                    float s = uVideoAspect / uScreenAspect;
                    uv.x = (uv.x - 0.5) / s + 0.5;
                } else {
                    float s = uScreenAspect / uVideoAspect;
                    uv.y = (uv.y - 0.5) / s + 0.5;
                }
            } else if (uFit < 1.5) {
                // crop: fill
                if (uScreenAspect > uVideoAspect) {
                    float s = uScreenAspect / uVideoAspect;
                    uv.y = (uv.y - 0.5) / s + 0.5;
                } else {
                    float s = uVideoAspect / uScreenAspect;
                    uv.x = (uv.x - 0.5) / s + 0.5;
                }
            }
            return uv;
        }

        void main() {
            vec2 uv = mapUv(vTexCoord);
            uv += (uTouch - 0.5) * 0.03;
            if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
                return;
            }
            vec3 c;
            if (uBlur > 0.001) {
                float r = uBlur * 0.02;
                c = vec3(0.0);
                c += texture2D(sTexture, uv + vec2(-r, -r)).rgb;
                c += texture2D(sTexture, uv + vec2( r, -r)).rgb;
                c += texture2D(sTexture, uv + vec2(-r,  r)).rgb;
                c += texture2D(sTexture, uv + vec2( r,  r)).rgb;
                c += texture2D(sTexture, uv).rgb;
                c /= 5.0;
            } else {
                c = texture2D(sTexture, uv).rgb;
            }
            c = (c - 0.5) * uContrast + 0.5;
            c *= uBrightness;
            float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
            c = mix(vec3(luma), c, uSaturation);
            gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
        }
    """.trimIndent()

    override fun onSizeChanged(w: Int, h: Int) {
        width = w; height = h
    }

    override fun start() {
        if (running) return
        val surface = holder.surface ?: return
        if (!egl.init(surface, width.coerceAtLeast(1), height.coerceAtLeast(1))) return
        program = GlUtil.program(vertexShader, fragmentShader)
        if (program == 0) { egl.release(); return }
        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
        uTexMatrix = GLES20.glGetUniformLocation(program, "uTexMatrix")
        uVideoAspect = GLES20.glGetUniformLocation(program, "uVideoAspect")
        uScreenAspect = GLES20.glGetUniformLocation(program, "uScreenAspect")
        uFit = GLES20.glGetUniformLocation(program, "uFit")
        uBrightness = GLES20.glGetUniformLocation(program, "uBrightness")
        uContrast = GLES20.glGetUniformLocation(program, "uContrast")
        uSaturation = GLES20.glGetUniformLocation(program, "uSaturation")
        uBlur = GLES20.glGetUniformLocation(program, "uBlur")
        uTouch = GLES20.glGetUniformLocation(program, "uTouch")
        quadBuffer = GlUtil.QUAD.toBuffer()
        uvBuffer = GlUtil.QUAD_UV.toBuffer()

        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        textureId = ids[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val st = SurfaceTexture(textureId)
        st.setOnFrameAvailableListener {
            frameAvailable = true
            drawFrame()
        }
        surfaceTexture = st
        val player = ExoPlayer.Builder(context).build()
        this.player = player
        player.setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            false // a wallpaper must never take audio focus from the user's music
        )
        player.setVideoSurface(Surface(st))
        player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
        player.repeatMode = if (config.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.volume = config.volume
        if (config.volume <= 0.001f) player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true).build()
        player.playbackParameters = androidx.media3.common.PlaybackParameters(config.speed.coerceIn(0.1f, 4f))
        player.prepare()
        player.playWhenReady = true
        player.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.height > 0) videoAspect = videoSize.width.toFloat() / videoSize.height.toFloat()
            }
            override fun onPositionDiscontinuity(
                oldPosition: androidx.media3.common.Player.PositionInfo,
                newPosition: androidx.media3.common.Player.PositionInfo,
                reason: Int
            ) {
                enforceTrimEnd(player)
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && !config.loop) {
                    player.seekTo(config.startMs.coerceAtLeast(0L))
                    player.play()
                }
            }
        })
        if (config.startMs > 0) player.seekTo(config.startMs)
        handler.post(trimWatcher)
        running = true
    }

    private val trimWatcher = object : Runnable {
        override fun run() {
            player?.let { enforceTrimEnd(it) }
            if (running) handler.postDelayed(this, 400L)
        }
    }

    private fun enforceTrimEnd(player: ExoPlayer) {
        val end = config.endMs
        if (end > config.startMs && end > 0 && player.currentPosition >= end) {
            player.seekTo(config.startMs.coerceAtLeast(0L))
            player.play()
        }
    }

    private fun drawFrame() {
        if (!running || !frameAvailable) return
        val st = surfaceTexture ?: return
        try { st.updateTexImage() } catch (t: Throwable) { return }
        st.getTransformMatrix(texMatrix)
        frameAvailable = false
        if (!egl.isValid) return
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "sTexture"), 0)
        GLES20.glUniformMatrix4fv(uTexMatrix, 1, false, texMatrix, 0)
        GLES20.glUniform1f(uVideoAspect, videoAspect)
        GLES20.glUniform1f(uScreenAspect, if (height > 0) width.toFloat() / height.toFloat() else 1f)
        GLES20.glUniform1f(uFit, when (config.fit) { FitMode.FIT -> 0f; FitMode.CROP -> 1f; FitMode.STRETCH -> 2f })
        GLES20.glUniform1f(uBrightness, config.brightness)
        GLES20.glUniform1f(uContrast, config.contrast)
        GLES20.glUniform1f(uSaturation, config.saturation)
        GLES20.glUniform1f(uBlur, config.blur)
        GLES20.glUniform2f(uTouch, touchX, touchY)
        quadBuffer?.let {
            it.position(0)
            GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, it)
            GLES20.glEnableVertexAttribArray(aPosition)
        }
        uvBuffer?.let {
            it.position(0)
            GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, it)
            GLES20.glEnableVertexAttribArray(aTexCoord)
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        if (!egl.swapBuffers()) {
            // EGL surface lost (display off, surface recreation): rebuild instead of drawing with stale state.
            needsRebuild = true
        }
    }

    /** True when the EGL surface died under us and the engine should rebuild the renderer. */
    @Volatile var needsRebuild: Boolean = false
        private set

    override fun stop() { release() }

    override fun release() {
        running = false
        handler.removeCallbacksAndMessages(null)
        player?.let { runCatching { it.stop(); it.release() } }
        player = null
        surfaceTexture?.let { runCatching { it.release() } }
        surfaceTexture = null
        if (textureId != 0) { GLES20.glDeleteTextures(1, intArrayOf(textureId), 0); textureId = 0 }
        if (program != 0) { GLES20.glDeleteProgram(program); program = 0 }
        egl.release()
    }

    override fun onTouch(x: Float, y: Float) { touchX = x; touchY = y }

    override fun onOffset(xOffset: Float, yOffset: Float) {
        touchX = (0.5f + xOffset * 0.5f).coerceIn(0f, 1f)
        touchY = (0.5f + yOffset * 0.5f).coerceIn(0f, 1f)
    }

    override fun onConfigChanged() {
        player?.let {
            it.volume = config.volume
            it.playbackParameters = androidx.media3.common.PlaybackParameters(config.speed.coerceIn(0.1f, 4f))
            it.repeatMode = if (config.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        }
        frameAvailable = true
        drawFrame()
    }
}

private fun FloatArray.toBuffer(): java.nio.FloatBuffer =
    java.nio.ByteBuffer.allocateDirect(size * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(this@toBuffer); position(0)
    }

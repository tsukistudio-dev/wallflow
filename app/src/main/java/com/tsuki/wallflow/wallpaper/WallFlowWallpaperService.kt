package com.tsuki.wallflow.wallpaper

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import com.tsuki.wallflow.data.ActiveWallpaperStore
import com.tsuki.wallflow.data.WallpaperType
import java.io.File

/**
 * The real Android live wallpaper. It renders whatever [ActiveWallpaperStore]
 * points at, keeps rendering when the app is closed, pauses when it is not
 * visible (screen off, other app on top, lock screen on some devices), and
 * releases every resource when the engine is destroyed.
 */
class WallFlowWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = FlowEngine()

    inner class FlowEngine : Engine() {

        private var renderer: WallpaperRenderer? = null
        private var visible = false
        private var width = 0
        private var height = 0
        private var sensorManager: SensorManager? = null
        private var rotationSensor: Sensor? = null
        private val handler = Handler(Looper.getMainLooper())
        private var lastGyroX = 0f
        private var lastGyroY = 0f

        private val activeChanged: () -> Unit = { handler.post { rebuild() } }

        private val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size >= 2) {
                    lastGyroX = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                    lastGyroY = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                    renderer?.onOffset(lastGyroX, lastGyroY)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)
            ActiveWallpaperStore.addListener(activeChanged)
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        }

        override fun onDestroy() {
            super.onDestroy()
            ActiveWallpaperStore.removeListener(activeChanged)
            handler.removeCallbacksAndMessages(null)
            teardown()
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            val r = renderer
            if (isVisible) {
                if (r == null) rebuild() else r.start()
                if (rotationSensor != null) {
                    runCatching { sensorManager?.registerListener(sensorListener, rotationSensor, SensorManager.SENSOR_DELAY_GAME) }
                }
            } else {
                r?.stop()
                runCatching { sensorManager?.unregisterListener(sensorListener) }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w
            height = h
            renderer?.onSizeChanged(w, h)
            // A rotation or resize rebuilds the GL surface so aspect handling stays correct.
            rebuild()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            teardown()
        }


        override fun onTouchEvent(event: MotionEvent) {
            if (event.actionMasked == MotionEvent.ACTION_MOVE || event.actionMasked == MotionEvent.ACTION_DOWN) {
                val nx = (event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
                val ny = (event.y / height.coerceAtLeast(1)).coerceIn(0f, 1f)
                renderer?.onTouch(nx, ny)
            }
            super.onTouchEvent(event)
        }

        private fun teardown() {
            runCatching { sensorManager?.unregisterListener(sensorListener) }
            renderer?.release()
            renderer = null
        }

        private fun rebuild() {
            teardown()
            if (!visible) return
            val active = ActiveWallpaperStore.get(this@WallFlowWallpaperService) ?: return
            if (width <= 0 || height <= 0) return
            val prefs = com.tsuki.wallflow.data.EnginePrefsStore.load(this@WallFlowWallpaperService)
            val renderer = when (active.type) {
                WallpaperType.VIDEO -> {
                    val path = active.filePath
                    if (path == null || !File(path).exists()) null
                    else GlVideoRenderer(applicationContext, File(path), active.config, surfaceHolder).also { it.onSizeChanged(width, height) }
                }
                WallpaperType.SHADER, WallpaperType.INTERACTIVE -> {
                    val preset = ShaderCatalog.byId(active.shaderId)
                    if (preset == null) null
                    else {
                        val fps = if (prefs.batterySaver) 30 else prefs.frameLimit
                        GlShaderRenderer(preset.fragment, active.config, surfaceHolder, fps).also { it.onSizeChanged(width, height) }
                    }
                }
                else -> {
                    val path = active.filePath
                    if (path == null || !File(path).exists()) null
                    else CanvasRenderer(File(path), active.config, surfaceHolder).also { it.onSizeChanged(width, height) }
                }
            }
            this.renderer = renderer
            renderer?.start()
        }
    }
}

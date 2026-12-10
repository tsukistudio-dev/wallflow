package com.tsuki.wallflow.wallpaper

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tsuki.wallflow.data.ActiveWallpaperStore
import com.tsuki.wallflow.data.AppDatabase
import com.tsuki.wallflow.data.PlaylistRepository
import java.util.concurrent.TimeUnit

/**
 * Rotates the active wallpaper on schedule. WorkManager runs it without the app
 * being open, which is the only Android-supported way to do this without a
 * foreground service.
 */
class RotationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val db = AppDatabase.get(ctx)
        val playlists = PlaylistRepository(db.playlists())
        val enabled = playlists.enabled().firstOrNull() ?: return Result.success()
        val items = playlists.itemsOf(enabled.id)
        if (items.isEmpty()) return Result.success()
        val currentId = ActiveWallpaperStore.get(ctx)?.id
        val next = if (enabled.random) {
            val candidates = items.filter { it.wallpaperId != currentId }.ifEmpty { items }
            candidates.random().wallpaperId
        } else {
            val index = items.indexOfFirst { it.wallpaperId == currentId }
            items[(index + 1).mod(items.size)].wallpaperId
        }
        val wallpaper = db.wallpapers().get(next)?.toModel() ?: return Result.success()
        ActiveWallpaperStore.set(ctx, wallpaper)
        if (wallpaper.type.isLive) WallpaperApplier.setLive(ctx, wallpaper)
        db.wallpapers().markUsed(wallpaper.id, System.currentTimeMillis())
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "wallflow-rotation"

        fun schedule(context: Context, intervalMinutes: Int, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) { wm.cancelUniqueWork(WORK_NAME); return }
            val request = PeriodicWorkRequestBuilder<RotationWorker>(
                intervalMinutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES
            ).setConstraints(Constraints.NONE).build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

package com.tsuki.wallflow.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

object FormatDetector {
    private const val MAX_HEADER = 4096

    /** Sniffs magic bytes first, then falls back to the file extension. */
    fun detect(file: File, mime: String? = null): WallpaperType? {
        val header = ByteArray(MAX_HEADER)
        val read = try {
            file.inputStream().use { it.read(header) }
        } catch (t: Throwable) { -1 }
        if (read > 12) {
            if (header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte()) return WallpaperType.GIF
            if (header[0] == 0x89.toByte() && header[1] == 'P'.code.toByte()) return WallpaperType.IMAGE
            if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte()) return WallpaperType.IMAGE
            if (isRiffWebp(header)) {
                val text = String(header, 0, read, Charsets.ISO_8859_1)
                return if (text.contains("ANIM") || text.contains("ANMF")) WallpaperType.ANIMATED_WEBP else WallpaperType.IMAGE
            }
            if (isMp4(header)) return WallpaperType.VIDEO
            if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() && header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()) return WallpaperType.VIDEO
        }
        return byExtension(file.name) ?: mimeToType(mime)
    }

    private fun isRiffWebp(h: ByteArray): Boolean =
        h[0] == 'R'.code.toByte() && h[1] == 'I'.code.toByte() && h[2] == 'F'.code.toByte() && h[3] == 'F'.code.toByte() &&
            h[8] == 'W'.code.toByte() && h[9] == 'E'.code.toByte() && h[10] == 'B'.code.toByte() && h[11] == 'P'.code.toByte()

    private fun isMp4(h: ByteArray): Boolean =
        h[4] == 'f'.code.toByte() && h[5] == 't'.code.toByte() && h[6] == 'y'.code.toByte() && h[7] == 'p'.code.toByte()

    fun byExtension(name: String): WallpaperType? = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg", "png", "webp" -> WallpaperType.IMAGE
        "gif" -> WallpaperType.GIF
        "mp4", "m4v", "webm", "mkv", "mov" -> WallpaperType.VIDEO
        else -> null
    }

    private fun mimeToType(mime: String?): WallpaperType? = when {
        mime == null -> null
        mime.startsWith("image/gif") -> WallpaperType.GIF
        mime.startsWith("image/webp") -> WallpaperType.IMAGE
        mime.startsWith("image/") -> WallpaperType.IMAGE
        mime.startsWith("video/") -> WallpaperType.VIDEO
        else -> null
    }

    fun isZip(name: String): Boolean = name.lowercase().endsWith(".zip")
}

data class MediaInfo(
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val frameRate: Float = 0f,
    val codec: String? = null
)

object MediaProbe {
    fun probe(file: File, type: WallpaperType): MediaInfo = try {
        when (type) {
            WallpaperType.VIDEO -> probeVideo(file)
            else -> probeImage(file)
        }
    } catch (t: Throwable) { MediaInfo() }

    private fun probeVideo(file: File): MediaInfo {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            fun int(key: Int) = r.extractMetadata(key)?.toIntOrNull() ?: 0
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val fps = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f
            return MediaInfo(int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT), duration, fps,
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE))
        } finally { r.release() }
    }

    private fun probeImage(file: File): MediaInfo {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return MediaInfo(opts.outWidth.coerceAtLeast(0), opts.outHeight.coerceAtLeast(0))
    }
}

sealed class ImportOutcome {
    data class Added(val wallpapers: List<Wallpaper>) : ImportOutcome()
    data class Failed(val message: String) : ImportOutcome()
    data class Partial(val wallpapers: List<Wallpaper>, val skipped: List<String>) : ImportOutcome()
}

class ImportManager(private val context: Context, private val dao: WallpaperDao) {

    private val dir: File get() = File(context.filesDir, "wallpapers").apply { mkdirs() }

    suspend fun importUris(uris: List<Uri>): ImportOutcome = withContext(Dispatchers.IO) {
        val added = mutableListOf<Wallpaper>()
        val skipped = mutableListOf<String>()
        for (uri in uris) {
            val name = displayName(uri) ?: "wallpaper"
            if (FormatDetector.isZip(name)) {
                when (val z = importZip(uri)) {
                    is ImportOutcome.Added -> added += z.wallpapers
                    is ImportOutcome.Partial -> { added += z.wallpapers; skipped += z.skipped }
                    is ImportOutcome.Failed -> skipped += "$name: ${z.message}"
                }
            } else {
                when (val one = importSingle(uri)) {
                    is Wallpaper -> added += one
                    else -> skipped += name
                }
            }
        }
        when {
            added.isEmpty() -> ImportOutcome.Failed(if (skipped.isEmpty()) "Nothing to import" else "Skipped: " + skipped.joinToString())
            skipped.isEmpty() -> ImportOutcome.Added(added)
            else -> ImportOutcome.Partial(added, skipped)
        }
    }

    private suspend fun importSingle(uri: Uri): Wallpaper? {
        val name = displayName(uri) ?: "wallpaper"
        val tmp = File(context.cacheDir, "incoming-" + UUID.randomUUID().toString())
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { out -> input.copyTo(out, 1 shl 16) }
            } ?: return null
            return importFile(tmp, name)
        } catch (t: Throwable) {
            return null
        } finally { tmp.delete() }
    }

    /** Copies a file into app storage (originals are never modified) and stores metadata. */
    suspend fun importFile(source: File, displayName: String): Wallpaper? {
        if (source.length() <= 0L) return null
        if (source.length() > 1_500L * 1024 * 1024) return null
        val type = FormatDetector.detect(source, null) ?: return null
        val free = dir.usableSpace
        if (free < source.length() * 2) return null
        val ext = displayName.substringAfterLast('.', "bin")
        val dest = File(dir, UUID.randomUUID().toString() + "." + ext)
        source.copyTo(dest, overwrite = true)
        val info = MediaProbe.probe(dest, type)
        val title = displayName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Wallpaper" }
        val entity = WallpaperEntity(
            title = title, type = type.name, filePath = dest.absolutePath, shaderId = null,
            mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase()) ?: "",
            width = info.width, height = info.height, durationMs = info.durationMs,
            frameRate = info.frameRate, codec = info.codec, sizeBytes = dest.length(),
            category = if (type == WallpaperType.VIDEO) "Video" else "Abstract", tags = "",
            configJson = WallpaperConfig.DEFAULT.toJson()
        )
        val id = dao.insert(entity)
        return entity.copy(id = id).toModel()
    }

    suspend fun importZip(uri: Uri): ImportOutcome = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "zip-" + UUID.randomUUID().toString()).apply { mkdirs() }
        val added = mutableListOf<Wallpaper>()
        val skipped = mutableListOf<String>()
        var entries = 0
        var totalBytes = 0L
        try {
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        entries++
                        if (entries > 500) break
                        val entryName = entry.name ?: continue
                        if (entry.isDirectory) continue
                        if (entryName.contains("..") || entryName.startsWith("/") || entryName.contains('\\')) { skipped += entryName; continue }
                        val safeName = entryName.substringAfterLast('/')
                        if (FormatDetector.byExtension(safeName) == null) { skipped += entryName; continue }
                        val out = File(temp, UUID.randomUUID().toString() + "." + safeName.substringAfterLast('.'))
                        var written = 0L
                        FileOutputStream(out).use { fos ->
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                val n = zip.read(buf)
                                if (n <= 0) break
                                written += n
                                totalBytes += n
                                if (written > 1_000L * 1024 * 1024 || totalBytes > 3_000L * 1024 * 1024) throw IllegalStateException("Archive too large")
                                fos.write(buf, 0, n)
                            }
                        }
                        importFile(out, safeName)?.let { added += it } ?: run { skipped += safeName }
                        out.delete()
                    }
                }
            }
        } catch (t: Throwable) {
            if (added.isEmpty()) return@withContext ImportOutcome.Failed("Could not read archive: ${t.message}")
        } finally { temp.deleteRecursively() }
        when {
            added.isEmpty() -> ImportOutcome.Failed("No supported wallpapers inside the archive")
            skipped.isEmpty() -> ImportOutcome.Added(added)
            else -> ImportOutcome.Partial(added, skipped)
        }
    }

    fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        } ?: uri.lastPathSegment
    } catch (t: Throwable) { uri.lastPathSegment }
}

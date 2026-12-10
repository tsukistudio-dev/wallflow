package com.tsuki.wallflow.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tsuki.wallflow.data.Wallpaper
import com.tsuki.wallflow.data.WallpaperType
import com.tsuki.wallflow.wallpaper.GlShaderRenderer
import com.tsuki.wallflow.wallpaper.ShaderThumbnail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Loads a thumbnail without touching the main thread: image bounds for stills, a frame for video. */
private suspend fun thumbnailFor(context: Context, w: Wallpaper, maxPx: Int = 512): Bitmap? = withContext(Dispatchers.IO) {
    if (w.type == WallpaperType.SHADER || w.type == WallpaperType.INTERACTIVE) {
        val cached = ShaderThumbnail.cachedFile(File(context.filesDir, "thumbs"), w.shaderId ?: "", w.config)
        return@withContext cached?.let { file -> BitmapFactory.decodeFile(file.absolutePath) }
    }
    val path = w.filePath ?: return@withContext null
    val file = File(path)
    if (!file.exists()) return@withContext null
    try {
        if (w.type == WallpaperType.VIDEO) {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(path)
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            retriever.release()
            frame?.let { bmp ->
                val scale = maxPx.toFloat() / maxOf(bmp.width, bmp.height)
                if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
            }
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeFile(path, opts)
        }
    } catch (t: Throwable) { null }
}

private fun shaderBrush(w: Wallpaper): Brush {
    val palette = GlShaderRenderer.palettes[(w.config.palette.coerceAtLeast(0)) % GlShaderRenderer.palettes.size]
    return Brush.linearGradient(
        listOf(
            Color(palette[0], palette[1], palette[2]),
            Color(palette[3], palette[4], palette[5])
        )
    )
}

@Composable
fun WallpaperThumb(wallpaper: Wallpaper, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, wallpaper.id, wallpaper.type, wallpaper.config.palette) {
        value = thumbnailFor(context, wallpaper)
    }
    val isShader = wallpaper.type == WallpaperType.SHADER || wallpaper.type == WallpaperType.INTERACTIVE
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val bmp = bitmap
        when {
            bmp != null -> androidx.compose.foundation.Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = wallpaper.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            isShader -> Box(Modifier.fillMaxSize().background(shaderBrush(wallpaper)))
            else -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
        }
        if (isShader) Icon(
            Icons.Filled.Bolt, contentDescription = null,
            tint = Color.White.copy(alpha = 0.75f),
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
fun WallpaperCard(
    wallpaper: Wallpaper,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 1.dp,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column {
            Box {
                WallpaperThumb(
                    wallpaper,
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.68f)
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                )
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = when (wallpaper.type) {
                            WallpaperType.VIDEO -> Icons.Filled.Movie
                            WallpaperType.SHADER, WallpaperType.INTERACTIVE -> Icons.Filled.Bolt
                            else -> Icons.Filled.Image
                        },
                        contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp)
                    )
                    Text(wallpaper.type.label, color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                if (isActive) Text(
                    "ACTIVE",
                    color = Color.Black,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondary)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                IconButton(onClick = onFavorite, modifier = Modifier.align(Alignment.BottomEnd)) {
                    Icon(
                        imageVector = if (wallpaper.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (wallpaper.favorite) "Remove from favorites" else "Add to favorites",
                        tint = if (wallpaper.favorite) Color(0xFFFF5C8A) else Color.White
                    )
                }
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(wallpaper.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(wallpaper.category, wallpaper.resolutionLabel).filter { it.isNotBlank() && it != "—" }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun EmptyState(title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceVariant))),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp)) }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 18.dp))
        Text(
            body, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        if (action != null) Box(Modifier.padding(top = 18.dp)) { action() }
    }
}

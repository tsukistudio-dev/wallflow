package com.tsuki.wallflow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tsuki.wallflow.data.FitMode
import com.tsuki.wallflow.data.Wallpaper
import com.tsuki.wallflow.data.WallpaperConfig
import com.tsuki.wallflow.data.WallpaperType
import com.tsuki.wallflow.ui.AppViewModel
import com.tsuki.wallflow.ui.components.WallpaperThumb
import com.tsuki.wallflow.wallpaper.WallpaperApplier
import com.tsuki.wallflow.wallpaper.WallpaperDestination

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(wallpaper: Wallpaper?, vm: AppViewModel, onBack: () -> Unit) {
    if (wallpaper == null) { onBack(); return }
    var config by remember(wallpaper.id) { mutableStateOf(wallpaper.config) }
    var showApply by remember { mutableStateOf(false) }
    var showPlaylists by remember { mutableStateOf(false) }
    val playlists by vm.playlistList.collectAsState()
    var applyMessage by remember { mutableStateOf<String?>(null) }

    fun update(new: WallpaperConfig) {
        config = new
        vm.saveConfig(wallpaper, new)
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(wallpaper.title) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            }
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.Black)
            ) {
                WallpaperThumb(wallpaper, Modifier.fillMaxWidth().padding(vertical = 0.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(wallpaper.type.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(wallpaper.resolutionLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (wallpaper.durationMs > 0) Text(wallpaper.durationLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (wallpaper.codec != null) Text(wallpaper.codec ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${wallpaper.sizeBytes / 1024} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = { showApply = true }, modifier = Modifier.fillMaxWidth()) { Text("Set wallpaper") }

            if (wallpaper.type == WallpaperType.VIDEO) {
                Card {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Video", style = MaterialTheme.typography.titleMedium)
                        SliderRow("Speed", config.speed, 0.25f..2f, String.format("%.2fx", config.speed)) { update(config.copy(speed = it)) }
                        SliderRow("Volume", config.volume, 0f..1f, if (config.volume <= 0.01f) "Muted" else "${(config.volume * 100).toInt()}%") { update(config.copy(volume = it)) }
                        SliderRow("Start (s)", config.startMs / 1000f, 0f..(wallpaper.durationMs / 1000f).coerceAtLeast(1f), "${config.startMs / 1000}s") { update(config.copy(startMs = (it * 1000).toLong())) }
                        SliderRow("End (s)", config.endMs / 1000f, 0f..(wallpaper.durationMs / 1000f).coerceAtLeast(1f), if (config.endMs == 0L) "End" else "${config.endMs / 1000}s") { update(config.copy(endMs = (it * 1000).toLong())) }
                        SwitchRow("Loop", config.loop) { update(config.copy(loop = it)) }
                        FitRow(config.fit) { update(config.copy(fit = it)) }
                        SliderRow("Brightness", config.brightness, 0.2f..1.8f, String.format("%.2f", config.brightness)) { update(config.copy(brightness = it)) }
                        SliderRow("Contrast", config.contrast, 0.2f..1.8f, String.format("%.2f", config.contrast)) { update(config.copy(contrast = it)) }
                        SliderRow("Saturation", config.saturation, 0f..2f, String.format("%.2f", config.saturation)) { update(config.copy(saturation = it)) }
                        SliderRow("Blur", config.blur, 0f..1f, String.format("%.2f", config.blur)) { update(config.copy(blur = it)) }
                    }
                }
            }
            if (wallpaper.type == WallpaperType.SHADER || wallpaper.type == WallpaperType.INTERACTIVE) {
                Card {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Shader", style = MaterialTheme.typography.titleMedium)
                        SliderRow("Animation speed", config.animationSpeed, 0.1f..3f, String.format("%.2fx", config.animationSpeed)) { update(config.copy(animationSpeed = it)) }
                        SliderRow("Density", config.density, 0.1f..3f, String.format("%.2f", config.density)) { update(config.copy(density = it)) }
                        SliderRow("Intensity", config.intensity, 0.1f..3f, String.format("%.2f", config.intensity)) { update(config.copy(intensity = it)) }
                        SliderRow("Glow", config.glow, 0f..3f, String.format("%.2f", config.glow)) { update(config.copy(glow = it)) }
                        SliderRow("Palette", config.palette.toFloat(), 0f..5f, "Palette ${config.palette + 1}") { update(config.copy(palette = it.toInt())) }
                        SwitchRow("Particles", config.particles) { update(config.copy(particles = it)) }
                        SwitchRow("Touch parallax", config.touchEnabled) { update(config.copy(touchEnabled = it)) }
                        SwitchRow("Gyroscope movement", config.gyro) { update(config.copy(gyro = it)) }
                    }
                }
            }
            if (wallpaper.type == WallpaperType.GIF || wallpaper.type == WallpaperType.ANIMATED_WEBP) {
                Card {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Animation", style = MaterialTheme.typography.titleMedium)
                        SwitchRow("Loop", config.loop) { update(config.copy(loop = it)) }
                        SliderRow("Brightness", config.brightness, 0.2f..1.8f, String.format("%.2f", config.brightness)) { update(config.copy(brightness = it)) }
                        SliderRow("Saturation", config.saturation, 0f..2f, String.format("%.2f", config.saturation)) { update(config.copy(saturation = it)) }
                        FitRow(config.fit) { update(config.copy(fit = it)) }
                    }
                }
            }
            if (wallpaper.type == WallpaperType.IMAGE) {
                Card {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Image", style = MaterialTheme.typography.titleMedium)
                        FitRow(config.fit) { update(config.copy(fit = it)) }
                        SliderRow("Brightness", config.brightness, 0.2f..1.8f, String.format("%.2f", config.brightness)) { update(config.copy(brightness = it)) }
                        SliderRow("Contrast", config.contrast, 0.2f..1.8f, String.format("%.2f", config.contrast)) { update(config.copy(contrast = it)) }
                        SliderRow("Saturation", config.saturation, 0f..2f, String.format("%.2f", config.saturation)) { update(config.copy(saturation = it)) }
                        SliderRow("Blur", config.blur, 0f..1f, String.format("%.2f", config.blur)) { update(config.copy(blur = it)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.toggleFavorite(wallpaper) }, modifier = Modifier.weight(1f)) {
                    Text(if (wallpaper.favorite) "Unfavorite" else "Favorite")
                }
                TextButton(onClick = { showPlaylists = true }, modifier = Modifier.weight(1f)) { Text("Add to playlist") }
            }
            Text(
                "Imported from your device · added ${java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(wallpaper.importedAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }

    if (showApply) {
        AlertDialog(
            onDismissRequest = { showApply = false },
            title = { Text("Set wallpaper") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (wallpaper.type.isLive)
                        "Live wallpapers run on the home screen. Android does not allow a live wallpaper on the lock screen, so the lock screen option sets a still frame there."
                    else "Choose where this image goes.")
                    if (!WallpaperApplier.lockScreenSupported()) Text("This device does not expose lock screen wallpapers.")
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        val r = vm.apply(wallpaper, WallpaperDestination.HOME); applyMessage = r.message; showApply = false
                    }) { Text("Home") }
                    if (WallpaperApplier.lockScreenSupported()) {
                        TextButton(onClick = {
                            val r = vm.apply(wallpaper, WallpaperDestination.LOCK); applyMessage = r.message; showApply = false
                        }) { Text("Lock") }
                        TextButton(onClick = {
                            val r = vm.apply(wallpaper, WallpaperDestination.BOTH); applyMessage = r.message; showApply = false
                        }) { Text("Both") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showApply = false }) { Text("Cancel") } }
        )
    }
    if (showPlaylists) {
        AlertDialog(
            onDismissRequest = { showPlaylists = false },
            title = { Text("Add to playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (playlists.isEmpty()) Text("No playlists yet. Create one in the Playlists tab.")
                    playlists.forEach { p ->
                        TextButton(onClick = { vm.addToPlaylist(p.id, wallpaper.id); showPlaylists = false }, modifier = Modifier.fillMaxWidth()) {
                            Text(p.name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlaylists = false }) { Text("Close") } }
        )
    }
    applyMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { applyMessage = null },
            title = { Text("Wallpaper") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { applyMessage = null }) { Text("OK") } }
        )
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueLabel: String, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun FitRow(fit: FitMode, onChange: (FitMode) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Scale", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FitMode.entries.forEach { mode ->
                TextButton(onClick = { onChange(mode) }) {
                    Text(
                        mode.name.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (mode == fit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

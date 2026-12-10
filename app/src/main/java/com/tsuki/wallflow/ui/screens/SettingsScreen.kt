package com.tsuki.wallflow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tsuki.wallflow.data.AppSettings
import com.tsuki.wallflow.data.ThemeMode
import com.tsuki.wallflow.ui.AppViewModel

private val accents = listOf(0xFF7C4DFF, 0xFF00E5FF, 0xFFFF5C8A, 0xFF34D399, 0xFFFFA53D)

@Composable
fun SettingsScreen(settings: AppSettings, vm: AppViewModel) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 18.dp))

        Section("Appearance") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val selected = settings.themeMode == mode
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { vm.setTheme(mode) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 10.dp)) {
                accents.forEach { color ->
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(color.toInt()))
                            .clickable { vm.setAccent(color) }
                    )
                }
            }
            SettingRow("Grid columns", "${settings.gridColumns}") {
                Slider(value = settings.gridColumns.toFloat(), onValueChange = { vm.setGrid(it.toInt().coerceIn(1, 4)) }, valueRange = 1f..4f, steps = 2)
            }
        }

        Section("Playback") {
            SettingSwitch("Battery-friendly mode (caps shader wallpapers at 30 fps)", settings.batterySaver) { vm.setBatterySaver(it) }
            Text(
                "Playback speed, volume and trim are set per wallpaper in its preview screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Section("Performance") {
            SettingRow("Shader frame-rate limit", if (settings.frameLimit == 0) "Unlimited" else "${settings.frameLimit} fps") {
                Slider(value = settings.frameLimit.toFloat(), onValueChange = { vm.setFrameLimit(it.toInt()) }, valueRange = 0f..60f, steps = 3)
            }
            Text(
                "Video wallpapers draw only when a frame is decoded, so a frame cap does not apply to them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Section("About") {
            Text("WallFlow 1.0.0", style = MaterialTheme.typography.titleMedium)
            Text(
                "Live wallpapers render through Android's WallpaperService, so they keep running when this app is closed. Imported files are copied into the app; your originals are never modified.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Discover contains only wallpapers that really exist: the built-in shader wallpapers are generated on your device, and everything else is what you imported. There is no pretend catalog.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() } }
    }
}

@Composable
private fun SettingRow(label: String, value: String, control: @Composable () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        control()
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

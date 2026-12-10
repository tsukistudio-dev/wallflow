package com.tsuki.wallflow.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tsuki.wallflow.data.PlaylistEntity
import com.tsuki.wallflow.data.Wallpaper
import com.tsuki.wallflow.ui.components.EmptyState

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    wallpapers: List<Wallpaper>,
    itemsOf: (Long) -> kotlinx.coroutines.flow.Flow<List<Long>>,
    onCreate: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onUpdate: (Long, Int, Boolean, Boolean) -> Unit,
    onRemoveItem: (Long, Long) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Playlists", style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
            FloatingActionButton(onClick = { showCreate = true }) { Icon(Icons.Filled.Add, contentDescription = "New playlist") }
        }
        if (playlists.isEmpty()) {
            EmptyState(
                "No playlists yet",
                "Create a playlist to rotate wallpapers automatically. Android schedules rotation with WorkManager, so it keeps running with the app closed.",
                Icons.Filled.PlaylistPlay
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(playlists, key = { it.id }) { p ->
                    Card {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${p.intervalMinutes} min · ${if (p.random) "Random" else "Sequential"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = p.enabled, onCheckedChange = { onUpdate(p.id, p.intervalMinutes, p.random, it) })
                                IconButton(onClick = { onDelete(p.id) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete playlist") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15, 30, 60, 180, 1440).forEach { minutes ->
                                    TextButton(onClick = { onUpdate(p.id, minutes, p.random, p.enabled) }) {
                                        Text(if (minutes >= 1440) "1d" else "${minutes}m", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                TextButton(onClick = { onUpdate(p.id, p.intervalMinutes, !p.random, p.enabled) }) { Text("Shuffle", style = MaterialTheme.typography.bodySmall) }
                            }
                            val itemIds by produceState<List<Long>>(emptyList(), p.id) {
                                itemsOf(p.id).collect { list -> value = list }
                            }
                            if (itemIds.isEmpty()) {
                                Text(
                                    "Empty. Open a wallpaper and use \"Add to playlist\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                itemIds.forEach { id ->
                                    val w = wallpapers.firstOrNull { it.id == id }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            w?.title ?: "Missing wallpaper #$id",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1
                                        )
                                        IconButton(onClick = { onRemoveItem(p.id, id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove from playlist")
                                        }
                                    }
                                }
                            }
                            Text(
                                if (p.enabled) "Rotation is on. WorkManager changes the wallpaper in the background." else "Rotation is off.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New playlist") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { if (name.isNotBlank()) { onCreate(name.trim()); name = ""; showCreate = false } }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

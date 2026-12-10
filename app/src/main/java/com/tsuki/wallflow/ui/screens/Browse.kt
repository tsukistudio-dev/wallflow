package com.tsuki.wallflow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tsuki.wallflow.data.Categories
import com.tsuki.wallflow.data.Wallpaper
import com.tsuki.wallflow.data.WallpaperType
import com.tsuki.wallflow.ui.components.EmptyState
import com.tsuki.wallflow.ui.components.WallpaperCard

@Composable
fun DiscoverScreen(
    wallpapers: List<Wallpaper>,
    activeId: Long,
    columns: Int,
    onOpen: (Wallpaper) -> Unit,
    onFavorite: (Wallpaper) -> Unit
) {
    var category by remember { mutableStateOf("Featured") }
    val filtered = remember(wallpapers, category) {
        when (category) {
            "Featured" -> wallpapers.sortedByDescending { it.builtIn }
            "Trending" -> wallpapers.sortedByDescending { it.lastUsedAt }
            "Recently added" -> wallpapers.sortedByDescending { it.importedAt }
            "Video" -> wallpapers.filter { it.type == WallpaperType.VIDEO }
            "Interactive" -> wallpapers.filter { it.type == WallpaperType.INTERACTIVE }
            else -> wallpapers.filter { it.category.equals(category, true) || it.tags.any { t -> t.equals(category, true) } }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            "Discover",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp)
        )
        Text(
            "Built-in shader wallpapers and everything in your library",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 12.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(Categories.ALL) { c ->
                FilterChip(selected = c == category, onClick = { category = c }, label = { Text(c) })
            }
        }
        if (filtered.isEmpty()) {
            EmptyState(
                title = "Nothing in $category yet",
                body = "Import your own wallpapers from the Library tab and tag them with this category.",
                icon = Icons.Filled.Image
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { w ->
                    WallpaperCard(w, onClick = { onOpen(w) }, onFavorite = { onFavorite(w) }, isActive = w.id == activeId)
                }
            }
        }
    }
}

@Composable
fun LibraryScreen(
    wallpapers: List<Wallpaper>,
    activeId: Long,
    columns: Int,
    onOpen: (Wallpaper) -> Unit,
    onFavorite: (Wallpaper) -> Unit,
    onImport: () -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<WallpaperType?>(null) }
    var sortNewest by remember { mutableStateOf(true) }
    val filtered = remember(wallpapers, query, typeFilter, sortNewest) {
        wallpapers
            .filter { w -> query.isBlank() || w.title.contains(query, true) || w.category.contains(query, true) || w.tags.any { it.contains(query, true) } }
            .filter { w -> typeFilter == null || w.type == typeFilter }
            .let { list -> if (sortNewest) list.sortedByDescending { w -> w.importedAt } else list.sortedBy { w -> w.title.lowercase() } }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 18.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Library", style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
                androidx.compose.material3.AssistChip(onClick = onImportZip, label = { Text("ZIP") })
                androidx.compose.foundation.layout.Spacer(Modifier.padding(3.dp))
                androidx.compose.material3.AssistChip(onClick = onImportFolder, label = { Text("Folder") })
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search name, category or tag") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = typeFilter == null, onClick = { typeFilter = null }, label = { Text("All") }) }
                items(WallpaperType.entries.toList()) { t ->
                    FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text(t.label) })
                }
                item { FilterChip(selected = !sortNewest, onClick = { sortNewest = !sortNewest }, label = { Text(if (sortNewest) "Newest" else "A–Z") }) }
            }
            if (filtered.isEmpty()) {
                EmptyState(
                    title = if (wallpapers.isEmpty()) "Your library is empty" else "No matches",
                    body = if (wallpapers.isEmpty())
                        "Import a video, GIF, animated WebP or image with the button below. Files are copied into the app, originals are never touched."
                    else "Try a different search or filter.",
                    icon = Icons.Filled.Image
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { w ->
                        WallpaperCard(w, onClick = { onOpen(w) }, onFavorite = { onFavorite(w) }, isActive = w.id == activeId)
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(20.dp), horizontalAlignment = Alignment.End) {
            ExtendedFloatingActionButton(
                onClick = onImport,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Import") }
            )
        }
    }
}

@Composable
fun FavoritesScreen(favorites: List<Wallpaper>, activeId: Long, columns: Int, onOpen: (Wallpaper) -> Unit, onFavorite: (Wallpaper) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text("Favorites", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp))
        if (favorites.isEmpty()) {
            EmptyState("No favorites yet", "Tap the heart on any wallpaper to keep it here.", Icons.Filled.FavoriteBorder)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(favorites, key = { it.id }) { w ->
                    WallpaperCard(w, onClick = { onOpen(w) }, onFavorite = { onFavorite(w) }, isActive = w.id == activeId)
                }
            }
        }
    }
}

@Composable
fun FeaturedStrip(wallpapers: List<Wallpaper>, onOpen: (Wallpaper) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(wallpapers) { w ->
            Box(
                Modifier
                    .height(150.dp)
                    .fillMaxWidth(0.8f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceVariant)))
            ) {
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Text(w.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(w.type.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

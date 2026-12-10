package com.tsuki.wallflow.ui

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tsuki.wallflow.ui.screens.DiscoverScreen
import com.tsuki.wallflow.ui.screens.FavoritesScreen
import com.tsuki.wallflow.ui.screens.LibraryScreen
import com.tsuki.wallflow.ui.screens.PlaylistsScreen
import com.tsuki.wallflow.ui.screens.PreviewScreen
import com.tsuki.wallflow.ui.screens.SettingsScreen
import com.tsuki.wallflow.ui.theme.WallFlowTheme
import com.tsuki.wallflow.wallpaper.RotationWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WallFlowRoot() }
    }
}

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("discover", "Discover", Icons.Filled.Explore),
    Tab("library", "Library", Icons.Filled.GridView),
    Tab("favorites", "Favorites", Icons.Filled.Favorite),
    Tab("playlists", "Playlists", Icons.Filled.PlaylistPlay),
    Tab("settings", "Settings", Icons.Filled.Settings)
)

@Composable
fun WallFlowRoot(vm: AppViewModel = viewModel()) {
    val settings by vm.settings.collectAsState()
    val wallpapers by vm.all.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val playlists by vm.playlistList.collectAsState()
    val activeId by vm.activeId.collectAsState()
    val importing by vm.importing.collectAsState()
    val message by vm.message.collectAsState()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        vm.import(uris)
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { vm.import(listOf(it)) }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let { tree ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val files = mutableListOf<Uri>()
            val root = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, tree)
            root?.listFiles()?.forEach { f ->
                if (f.isFile && com.tsuki.wallflow.data.FormatDetector.byExtension(f.name ?: "") != null) files += f.uri
            }
            vm.import(files)
        }
    }

    LaunchedEffect(playlists) {
        val enabled = playlists.firstOrNull { it.enabled }
        RotationWorker.schedule(context, enabled?.intervalMinutes ?: 60, enabled != null)
    }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.clearMessage() }
    }

    WallFlowTheme(mode = settings.themeMode, accent = settings.accent) {
        val backStack by nav.currentBackStackEntryAsState()
        val current = backStack?.destination?.route
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (current != null && current.startsWith("preview").not()) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = current == tab.route,
                                onClick = { nav.navigate(tab.route) { launchSingleTop = true } },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).navigationBarsPadding()) {
                NavHost(navController = nav, startDestination = "discover") {
                    composable("discover") {
                        DiscoverScreen(
                            wallpapers = wallpapers,
                            activeId = activeId,
                            columns = settings.gridColumns,
                            onOpen = { nav.navigate("preview/${it.id}") },
                            onFavorite = { vm.toggleFavorite(it) }
                        )
                    }
                    composable("library") {
                        LibraryScreen(
                            wallpapers = wallpapers,
                            activeId = activeId,
                            columns = settings.gridColumns,
                            onOpen = { nav.navigate("preview/${it.id}") },
                            onFavorite = { vm.toggleFavorite(it) },
                            onImport = { importLauncher.launch(arrayOf("image/*", "video/*")) },
                            onImportFolder = { folderLauncher.launch(null) },
                            onImportZip = { zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) }
                        )
                    }
                    composable("favorites") {
                        FavoritesScreen(
                            favorites = favorites,
                            activeId = activeId,
                            columns = settings.gridColumns,
                            onOpen = { nav.navigate("preview/${it.id}") },
                            onFavorite = { vm.toggleFavorite(it) }
                        )
                    }
                    composable("playlists") {
                        PlaylistsScreen(
                            playlists = playlists,
                            wallpapers = wallpapers,
                            itemsOf = { id -> vm.playlists.items(id).map { list -> list.map { it.wallpaperId } } },
                            onCreate = { vm.createPlaylist(it) },
                            onDelete = { vm.deletePlaylist(it) },
                            onUpdate = { id, minutes, random, enabled ->
                                vm.updatePlaylist(id, minutes, random, enabled)
                                RotationWorker.schedule(context, minutes, enabled)
                            },
                            onRemoveItem = { playlistId, wallpaperId -> vm.removeFromPlaylist(playlistId, wallpaperId) }
                        )
                    }
                    composable("settings") { SettingsScreen(settings, vm) }
                    composable("preview/{id}") { entry ->
                        val id = entry.arguments?.getString("id")?.toLongOrNull() ?: -1L
                        val wallpaper = wallpapers.firstOrNull { it.id == id }
                        PreviewScreen(wallpaper = wallpaper, vm = vm, onBack = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}

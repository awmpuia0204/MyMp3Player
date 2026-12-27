package com.example.mymp3player

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableHighRefreshRate()
        setContent { Mp3PlayerRoot() }
    }

    private fun enableHighRefreshRate() {
        val bestMode = display?.supportedModes?.maxByOrNull { it.refreshRate }
        if (bestMode != null) {
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
                preferredRefreshRate = bestMode.refreshRate
            }
        }
    }
}

@Composable
fun Mp3PlayerRoot() {
    val context = LocalContext.current
    var themeMode by remember { mutableStateOf(loadThemeMode(context)) }
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = if (isDark) {
        darkColorScheme(
            primary = Color.White,
            onPrimary = Color.Black,
            secondary = Color(0xFFD4D4D4),
            onSecondary = Color.Black,
            background = Color.Black,
            surface = Color(0xFF121212),
            surfaceVariant = Color(0xFF1E1E1E),
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFB0B0B0)
        )
    } else {
        lightColorScheme(
            primary = Color.Black,
            onPrimary = Color.White,
            secondary = Color(0xFF404040),
            onSecondary = Color.White,
            background = Color.White,
            surface = Color(0xFFF7F7F7),
            surfaceVariant = Color(0xFFEAEAEA),
            onSurface = Color(0xFF0A0A0A),
            onSurfaceVariant = Color(0xFF525252)
        )
    }
    MaterialTheme(colorScheme = scheme) {
        Mp3PlayerScreen(
            themeMode = themeMode,
            onCycleTheme = {
                val next = when (themeMode) {
                    AppThemeMode.SYSTEM -> AppThemeMode.DARK
                    AppThemeMode.DARK -> AppThemeMode.LIGHT
                    AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
                }
                themeMode = next
                saveThemeMode(context, next)
                Toast.makeText(context, "Theme: ${next.label}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun Mp3PlayerScreen(themeMode: AppThemeMode, onCycleTheme: () -> Unit) {
    val context = LocalContext.current
    val audioPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val reqPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    var hasPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, audioPerm) == PackageManager.PERMISSION_GRANTED) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { hasPerm = it[audioPerm] == true }

    var songs by remember { mutableStateOf<List<LocalSong>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var includeAllAudio by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf(SortBy.NAME) }
    var showSortMenu by remember { mutableStateOf(false) }

    var activeTab by remember { mutableIntStateOf(0) }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }

    var favoriteIds by remember { mutableStateOf(loadFavorites(context)) }
    var playlists by remember { mutableStateOf(loadPlaylists(context)) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var playlistTargetIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var bulkAddPlaylistId by remember { mutableStateOf<String?>(null) }
    var renamePlaylistTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    var coverPickerPlaylistId by remember { mutableStateOf<String?>(null) }

    var showExpandedPlayer by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var actionSheetSong by remember { mutableStateOf<LocalSong?>(null) }
    var infoSong by remember { mutableStateOf<LocalSong?>(null) }
    var renameSong by remember { mutableStateOf<LocalSong?>(null) }
    var pendingRename by remember { mutableStateOf<Pair<LocalSong, String>?>(null) }
    var pendingDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var restoredLastSession by remember { mutableStateOf(false) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var currentId by remember { mutableStateOf<Long?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffleOn by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    val coverPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val plId = coverPickerPlaylistId; coverPickerPlaylistId = null
        if (uri != null && plId != null) {
            playlists = savePlaylistCover(context, playlists, plId, uri)
            Toast.makeText(context, "Cover updated", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleSelect(songId: Long) {
        selectedIds = if (songId in selectedIds) selectedIds - songId else selectedIds + songId
    }

    fun setQueueAndPlay(list: List<LocalSong>, startIndex: Int, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        controller?.let { mc ->
            mc.shuffleModeEnabled = shuffle
            mc.setMediaItems(list.map {
                MediaItem.Builder().setUri(it.uri).setMediaId(it.id.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build()).build()
            }, startIndex.coerceIn(0, list.lastIndex), 0L)
            mc.prepare(); mc.play()
        }
    }

    fun scan(reset: Boolean = false) {
        val found = scanDeviceAudio(context, includeAllAudio, sortBy)
        songs = found
        val mc = controller ?: return
        if (found.isEmpty()) return
        if (!restoredLastSession && mc.mediaItemCount == 0) {
            restoredLastSession = true
            val saved = loadLastPlayback(context)
            val savedIdx = if (saved != null) found.indexOfFirst { it.id == saved.first } else -1
            mc.setMediaItems(found.map {
                MediaItem.Builder().setUri(it.uri).setMediaId(it.id.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build()).build()
            }, if (savedIdx >= 0) savedIdx else 0, if (savedIdx >= 0) saved!!.second else 0L)
            mc.prepare()
            if (savedIdx >= 0) { currentId = saved!!.first; positionMs = saved.second; durationMs = found[savedIdx].durationMs }
        } else if (reset && mc.mediaItemCount == 0) {
            mc.setMediaItems(found.map {
                MediaItem.Builder().setUri(it.uri).setMediaId(it.id.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build()).build()
            })
            mc.prepare()
        }
    }

    fun cycleSpeed() {
        val next = SPEED_OPTIONS[(SPEED_OPTIONS.indexOf(playbackSpeed) + 1) % SPEED_OPTIONS.size]
        playbackSpeed = next; controller?.setPlaybackSpeed(next)
    }

    fun handleDeleted(ids: Set<Long>) {
        favoriteIds = pruneDeletedFavorites(context, favoriteIds, ids)
        playlists = pruneDeletedFromPlaylists(context, playlists, ids)
        controller?.let { mc ->
            for (i in (mc.mediaItemCount - 1) downTo 0) {
                val itemId = mc.getMediaItemAt(i).mediaId.toLongOrNull()
                if (itemId != null && itemId in ids) mc.removeMediaItem(i)
            }
        }
        if (currentId != null && currentId in ids) currentId = controller?.currentMediaItem?.mediaId?.toLongOrNull()
        selectionMode = false; selectedIds = emptySet()
        Toast.makeText(context, "Deleted ${ids.size} file(s)", Toast.LENGTH_SHORT).show()
        scan(reset = false)
    }

    val writePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val pair = pendingRename; pendingRename = null
        if (res.resultCode == Activity.RESULT_OK && pair != null) {
            val ok = runCatching { renameAudioFile(context, pair.first, pair.second) }.getOrDefault(false)
            Toast.makeText(context, if (ok) "Renamed" else "Rename failed", Toast.LENGTH_SHORT).show()
            if (ok) scan(reset = false)
        }
    }

    val deletePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val ids = pendingDeleteIds; pendingDeleteIds = emptySet()
        if (res.resultCode == Activity.RESULT_OK && ids.isNotEmpty()) handleDeleted(ids)
    }

    fun tryRename(song: LocalSong, newName: String) {
        try {
            val ok = renameAudioFile(context, song, newName)
            Toast.makeText(context, if (ok) "Renamed" else "Rename failed", Toast.LENGTH_SHORT).show()
            if (ok) scan(reset = false)
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pendingRename = song to newName
                val pi = MediaStore.createWriteRequest(context.contentResolver, listOf(song.uri))
                writePermLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } else Toast.makeText(context, "Permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestDelete(targets: List<LocalSong>) {
        if (targets.isEmpty()) return
        val ids = targets.map { it.id }.toSet()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pi = MediaStore.createDeleteRequest(context.contentResolver, targets.map { it.uri })
                pendingDeleteIds = ids
                deletePermLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            }.onFailure { Toast.makeText(context, "Could not request delete", Toast.LENGTH_SHORT).show() }
        } else {
            val removed = targets.filter { runCatching { context.contentResolver.delete(it.uri, null, null) > 0 }.getOrDefault(false) }.map { it.id }.toSet()
            if (removed.isNotEmpty()) handleDeleted(removed) else Toast.makeText(context, "Delete failed", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var listener: Player.Listener? = null
        future.addListener({
            val mc = future.get(); controller = mc
            isPlaying = mc.isPlaying; shuffleOn = mc.shuffleModeEnabled; repeatMode = mc.repeatMode
            playbackSpeed = mc.playbackParameters.speed; currentId = mc.currentMediaItem?.mediaId?.toLongOrNull()
            durationMs = mc.duration.coerceAtLeast(0L); positionMs = mc.currentPosition.coerceAtLeast(0L)
            listener = object : Player.Listener {
                override fun onIsPlayingChanged(p: Boolean) {
                    isPlaying = p; val id = mc.currentMediaItem?.mediaId?.toLongOrNull()
                    if (!p && id != null) saveLastPlayback(context, id, mc.currentPosition)
                }
                override fun onShuffleModeEnabledChanged(s: Boolean) { shuffleOn = s }
                override fun onRepeatModeChanged(m: Int) { repeatMode = m }
                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    val id = item?.mediaId?.toLongOrNull()
                    currentId = id; durationMs = mc.duration.coerceAtLeast(0L); positionMs = 0L
                    if (id != null) saveLastPlayback(context, id, 0L)
                }
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) durationMs = mc.duration.coerceAtLeast(0L)
                }
            }
            mc.addListener(listener!!)
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            val id = controller?.currentMediaItem?.mediaId?.toLongOrNull()
            if (id != null) saveLastPlayback(context, id, controller?.currentPosition ?: 0L)
            listener?.let { controller?.removeListener(it) }; MediaController.releaseFuture(future)
        }
    }

    
    LaunchedEffect(hasPerm, controller, includeAllAudio, sortBy) { if (hasPerm) scan(reset = !isPlaying) }
    LaunchedEffect(isPlaying, controller) {
        while (isPlaying) {
            val pos = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            positionMs = pos; currentId?.let { saveLastPlayback(context, it, pos) }; delay(1000L)
        }
    }

    val visibleSongs = remember(songs, search) {
        if (search.isBlank()) songs else songs.filter { it.title.contains(search, true) || it.artist.contains(search, true) }
    }
    val openPl = playlists.firstOrNull { it.id == openPlaylistId }
    val likedSongs = remember(songs, favoriteIds) { songs.filter { it.id in favoriteIds } }
    val plSongs = remember(songs, openPl?.songIds) { if (openPl == null) emptyList() else songs.filter { it.id in openPl.songIds } }
    val currentSelectableSongs = when {
        activeTab == 0 -> visibleSongs
        openPlaylistId == "LIKED" -> likedSongs
        openPl != null -> plSongs
        else -> emptyList()
    }
    val allSelected = currentSelectableSongs.isNotEmpty() && currentSelectableSongs.all { it.id in selectedIds }
    val canRemove = activeTab == 1 && (openPlaylistId == "LIKED" || openPl != null)
    val activeSong = songs.firstOrNull { it.id == currentId }

    val sysTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val sysBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topPad = sysTop + 82.dp
    val bottomPad = sysBottom + when {
        selectionMode -> 104.dp
        activeSong != null && controller != null -> 236.dp
        else -> 88.dp
    }

    LiquidGlassScaffold(
        themeMode = themeMode,
        content = {
            val palette = LocalGlassPalette.current
            if (!hasPerm) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LiquidGlassBox(shape = RoundedCornerShape(50), alpha = 0.14f, onClick = { permLauncher.launch(reqPerms) }) {
                        Text("Allow Audio Access", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
                    }
                }
            } else if (activeTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPad, bottom = bottomPad),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "search_bar") {
                        LiquidGlassBox(modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp), shape = RoundedCornerShape(50), alpha = 0.10f) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Search, null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (search.isEmpty()) Text("Search songs or artists...", color = palette.textSecondary, fontSize = 14.sp)
                                    BasicTextField(
                                        value = search, onValueChange = { search = it }, singleLine = true,
                                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                                        cursorBrush = SolidColor(palette.accent), modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (search.isNotEmpty()) {
                                    Icon(Icons.Default.Close, "Clear", tint = palette.textSecondary, modifier = Modifier.size(18.dp).clickable { search = "" })
                                }
                            }
                        }
                    }
                    items(visibleSongs, key = { it.id }) { song ->
                        val active = song.id == currentId
                        val isFav = song.id in favoriteIds
                        val isSelected = song.id in selectedIds
                        LiquidGlassBox(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            alpha = when { isSelected -> 0.24f; active -> 0.18f; else -> 0.06f },
                            onClick = {
                                if (selectionMode) toggleSelect(song.id)
                                else {
                                    val idx = visibleSongs.indexOfFirst { it.id == song.id }
                                    if (idx >= 0) setQueueAndPlay(visibleSongs, idx)
                                }
                            },
                            onLongClick = { if (selectionMode) toggleSelect(song.id) else actionSheetSong = song }
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.MusicNote, null, tint = if (active || isSelected) palette.accent else palette.textSecondary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(song.title, color = if (active || isSelected) palette.accent else palette.textPrimary, fontWeight = if (active || isSelected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${song.artist} · ${formatSize(song.sizeBytes)}", color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(8.dp))
                                if (selectionMode) {
                                    GlassSelectCheck(selected = isSelected)
                                } else {
                                    Text(formatTime(song.durationMs), color = palette.textSecondary, fontSize = 11.sp)
                                    Spacer(Modifier.width(4.dp))
                                    IconButton(onClick = { favoriteIds = toggleFavorite(context, favoriteIds, song.id) }, modifier = Modifier.size(34.dp)) {
                                        Icon(if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite", tint = if (isFav) Color(0xFFFF6B8A) else palette.textSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (openPlaylistId == null) {
                YourLibraryView(
                    playlists = playlists, likedCount = favoriteIds.size,
                    topPadding = topPad, bottomPadding = bottomPad,
                    onOpenLiked = { openPlaylistId = "LIKED" },
                    onOpenPlaylist = { openPlaylistId = it.id },
                    onCreatePlaylist = { showCreatePlaylist = true }
                )
            } else if (openPlaylistId == "LIKED") {
                PlaylistDetailView(
                    title = "Liked Songs", coverPath = null, isLikedSongs = true,
                    songs = likedSongs, currentId = currentId, favoriteIds = favoriteIds,
                    selectionMode = selectionMode, selectedIds = selectedIds,
                    topPadding = topPad, bottomPadding = bottomPad,
                    onBack = { selectionMode = false; selectedIds = emptySet(); openPlaylistId = null },
                    onPickCover = {}, onPlayAll = { shuf -> setQueueAndPlay(likedSongs, 0, shuf) },
                    onPlaySong = { s -> setQueueAndPlay(likedSongs, likedSongs.indexOfFirst { it.id == s.id }) },
                    onToggleSelect = ::toggleSelect,
                    onToggleFavorite = { favoriteIds = toggleFavorite(context, favoriteIds, it) },
                    onLongPressSong = { actionSheetSong = it },
                    onAddSongs = {}, onRenamePlaylist = {}, onDeletePlaylist = {}
                )
            } else if (openPl != null) {
                PlaylistDetailView(
                    title = openPl.name, coverPath = openPl.coverPath, isLikedSongs = false,
                    songs = plSongs, currentId = currentId, favoriteIds = favoriteIds,
                    selectionMode = selectionMode, selectedIds = selectedIds,
                    topPadding = topPad, bottomPadding = bottomPad,
                    onBack = { selectionMode = false; selectedIds = emptySet(); openPlaylistId = null },
                    onPickCover = { coverPickerPlaylistId = openPl.id; coverPickerLauncher.launch("image/*") },
                    onPlayAll = { shuf -> setQueueAndPlay(plSongs, 0, shuf) },
                    onPlaySong = { s -> setQueueAndPlay(plSongs, plSongs.indexOfFirst { it.id == s.id }) },
                    onToggleSelect = ::toggleSelect,
                    onToggleFavorite = { favoriteIds = toggleFavorite(context, favoriteIds, it) },
                    onLongPressSong = { actionSheetSong = it },
                    onAddSongs = { bulkAddPlaylistId = openPl.id },
                    onRenamePlaylist = { renamePlaylistTarget = openPl },
                    onDeletePlaylist = { playlists = deletePlaylist(context, playlists, openPl.id); openPlaylistId = null }
                )
            }
        },
        overlay = {
            Box(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
                if (selectionMode) {
                    FloatingSelectionTopBar(
                        selectedCount = selectedIds.size, allSelected = allSelected,
                        onCancel = { selectionMode = false; selectedIds = emptySet() },
                        onToggleSelectAll = { selectedIds = if (allSelected) emptySet() else currentSelectableSongs.map { it.id }.toSet() }
                    )
                } else {
                    FloatingTopBar(
                        songCount = songs.size, hasPerm = hasPerm, includeAllAudio = includeAllAudio,
                        sortBy = sortBy, themeMode = themeMode, showSortMenu = showSortMenu,
                        onCycleTheme = onCycleTheme, onToggleAllAudio = { includeAllAudio = !includeAllAudio },
                        onOpenSortMenu = { showSortMenu = true }, onDismissSortMenu = { showSortMenu = false },
                        onSelectSort = { sortBy = it; showSortMenu = false }, onRescan = { scan(reset = false) }
                    )
                }
            }
            if (hasPerm) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectionMode) {
                        FloatingSelectionActionBar(
                            enabled = selectedIds.isNotEmpty(), canRemove = canRemove,
                            onAddToPlaylist = { if (selectedIds.isNotEmpty()) playlistTargetIds = selectedIds },
                            onRemove = {
                                if (openPlaylistId == "LIKED") {
                                    favoriteIds = pruneDeletedFavorites(context, favoriteIds, selectedIds)
                                    Toast.makeText(context, "Removed from Liked Songs", Toast.LENGTH_SHORT).show()
                                } else if (openPl != null) {
                                    playlists = removeSongsFromPlaylist(context, playlists, openPl.id, selectedIds)
                                    Toast.makeText(context, "Removed from ${openPl.name}", Toast.LENGTH_SHORT).show()
                                }
                                selectionMode = false; selectedIds = emptySet()
                            },
                            onDelete = { if (selectedIds.isNotEmpty()) requestDelete(songs.filter { it.id in selectedIds }) }
                        )
                    } else {
                        if (activeSong != null && controller != null) {
                            FloatingLiquidGlassPlayerBar(
                                song = activeSong, isPlaying = isPlaying, shuffleOn = shuffleOn, repeatMode = repeatMode,
                                playbackSpeed = playbackSpeed, positionMs = positionMs,
                                durationMs = if (durationMs > 0L) durationMs else activeSong.durationMs,
                                onExpand = { showExpandedPlayer = true },
                                onSeek = { positionMs = it; controller?.seekTo(it); saveLastPlayback(context, activeSong.id, it) },
                                onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                                onPrev = { controller?.seekToPrevious() }, onNext = { controller?.seekToNext() },
                                onShuffle = { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } },
                                onCycleSpeed = { cycleSpeed() },
                                onRepeat = {
                                    controller?.let { mc ->
                                        mc.repeatMode = when (mc.repeatMode) {
                                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                            else -> Player.REPEAT_MODE_OFF
                                        }
                                    }
                                }
                            )
                        }
                        FloatingNavBar(
                            activeTab = activeTab,
                            onSelectTab = { tab -> activeTab = tab; selectionMode = false; selectedIds = emptySet() }
                        )
                    }
                }
            }
        }
    )

    actionSheetSong?.let { song ->
        SongActionsSheet(
            song = song,
            onDismiss = { actionSheetSong = null },
            onSelectMultiple = { selectionMode = true; selectedIds = setOf(song.id); actionSheetSong = null },
            onAddToPlaylist = { playlistTargetIds = setOf(song.id); actionSheetSong = null },
            onShare = { actionSheetSong = null; shareAudioFile(context, song) },
            onRename = { renameSong = song; actionSheetSong = null },
            onShowInfo = { infoSong = song; actionSheetSong = null },
            onDelete = { actionSheetSong = null; requestDelete(listOf(song)) }
        )
    }

    if (showExpandedPlayer && activeSong != null && controller != null) {
        ExpandedNowPlayingSheet(
            song = activeSong, isPlaying = isPlaying, isFavorite = activeSong.id in favoriteIds,
            shuffleOn = shuffleOn, repeatMode = repeatMode, playbackSpeed = playbackSpeed,
            positionMs = positionMs, durationMs = if (durationMs > 0L) durationMs else activeSong.durationMs,
            onDismiss = { showExpandedPlayer = false },
            onSeek = { positionMs = it; controller?.seekTo(it); saveLastPlayback(context, activeSong.id, it) },
            onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
            onPrev = { controller?.seekToPrevious() }, onNext = { controller?.seekToNext() },
            onShuffle = { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } },
            onToggleFavorite = { favoriteIds = toggleFavorite(context, favoriteIds, activeSong.id) },
            onCycleSpeed = { cycleSpeed() },
            onRepeat = {
                controller?.let { mc ->
                    mc.repeatMode = when (mc.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            }
        )
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("New Playlist") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Playlist name") }) },
            confirmButton = { TextButton(onClick = { if (name.isNotBlank()) { playlists = createPlaylist(context, playlists, name); showCreatePlaylist = false } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") } }
        )
    }

    renamePlaylistTarget?.let { pl ->
        var name by remember(pl.id) { mutableStateOf(pl.name) }
        AlertDialog(
            onDismissRequest = { renamePlaylistTarget = null },
            title = { Text("Rename Playlist") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Playlist name") }) },
            confirmButton = { TextButton(onClick = { playlists = renamePlaylist(context, playlists, pl.id, name); renamePlaylistTarget = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renamePlaylistTarget = null }) { Text("Cancel") } }
        )
    }

    bulkAddPlaylistId?.let { plId ->
        playlists.firstOrNull { it.id == plId }?.let { pl ->
            BulkAddSongsDialog(
                allSongs = songs, selectedIds = pl.songIds,
                onToggleSong = { songId -> playlists = toggleSongInPlaylist(context, playlists, plId, songId) },
                onDismiss = { bulkAddPlaylistId = null }
            )
        }
    }

    if (playlistTargetIds.isNotEmpty()) {
        val isSingle = playlistTargetIds.size == 1
        val singleId = playlistTargetIds.first()
        AlertDialog(
            onDismissRequest = { playlistTargetIds = emptySet() },
            title = { Text(if (isSingle) "Add to Playlist" else "Add ${playlistTargetIds.size} Songs", maxLines = 1) },
            text = {
                if (playlists.isEmpty()) Text("No playlists yet. Tap '+ New' to create one.")
                else LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        val allIn = playlistTargetIds.all { it in pl.songIds }
                        val apply: () -> Unit = {
                            if (isSingle) playlists = toggleSongInPlaylist(context, playlists, pl.id, singleId)
                            else {
                                playlists = addSongsToPlaylist(context, playlists, pl.id, playlistTargetIds)
                                Toast.makeText(context, "Added to ${pl.name}", Toast.LENGTH_SHORT).show()
                            }
                        }
                                                Row(modifier = Modifier.fillMaxWidth().clickable(onClick = apply).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = allIn, onCheckedChange = { apply() })
                            Spacer(Modifier.width(8.dp))
                            Text("${pl.name} (${pl.songIds.size})")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCreatePlaylist = true }) { Text("+ New") } },
            dismissButton = {
                TextButton(onClick = {
                    playlistTargetIds = emptySet()
                    if (!isSingle) { selectionMode = false; selectedIds = emptySet() }
                }) { Text("Done") }
            }
        )
    }

    infoSong?.let { song ->
        AlertDialog(
            onDismissRequest = { infoSong = null },
            title = { Text("File Info", maxLines = 1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Name: ${song.displayName}")
                    Text("Artist: ${song.artist}")
                    Text("Size: ${formatSize(song.sizeBytes)} · ${formatTime(song.durationMs)}")
                    Text("Date: ${formatDate(song.dateAddedSec)}")
                    Text("Folder: ${song.relativePath}")
                }
            },
            confirmButton = { TextButton(onClick = { renameSong = song; infoSong = null }) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { infoSong = null }) { Text("Close") } }
        )
    }

    renameSong?.let { song ->
        var text by remember(song.id) { mutableStateOf(song.displayName.substringBeforeLast(".")) }
        AlertDialog(
            onDismissRequest = { renameSong = null },
            title = { Text("Rename Audio") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("New file name") }) },
            confirmButton = { TextButton(onClick = { tryRename(song, text); renameSong = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renameSong = null }) { Text("Cancel") } }
        )
    }
}

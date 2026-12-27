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
    MaterialTheme(colorScheme = if (isDark) darkColorScheme() else lightColorScheme()) {
        LiquidGlassBackground(themeMode = themeMode) {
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
}

@Composable
fun Mp3PlayerScreen(themeMode: AppThemeMode, onCycleTheme: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalGlassPalette.current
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

    // Navigation: 0 = Songs, 1 = Library
    var activeTab by remember { mutableIntStateOf(0) }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }

    var favoriteIds by remember { mutableStateOf(loadFavorites(context)) }
    var playlists by remember { mutableStateOf(loadPlaylists(context)) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var bulkAddPlaylistId by remember { mutableStateOf<String?>(null) }
    var renamePlaylistTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    var coverPickerPlaylistId by remember { mutableStateOf<String?>(null) }
    var songPlaylistDialogTarget by remember { mutableStateOf<LocalSong?>(null) }

    var showExpandedPlayer by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var actionSheetSong by remember { mutableStateOf<LocalSong?>(null) }
    var infoSong by remember { mutableStateOf<LocalSong?>(null) }
    var renameSong by remember { mutableStateOf<LocalSong?>(null) }
    var pendingRename by remember { mutableStateOf<Pair<LocalSong, String>?>(null) }
    var restoredLastSession by remember { mutableStateOf(false) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var currentId by remember { mutableStateOf<Long?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffleOn by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    val coverPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val plId = coverPickerPlaylistId
        coverPickerPlaylistId = null
        if (uri != null && plId != null) {
            playlists = savePlaylistCover(context, playlists, plId, uri)
            Toast.makeText(context, "Cover updated", Toast.LENGTH_SHORT).show()
        }
    }

    fun setQueueAndPlay(list: List<LocalSong>, startIndex: Int, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        controller?.let { mc ->
            mc.shuffleModeEnabled = shuffle
            mc.setMediaItems(list.map {
                MediaItem.Builder().setUri(it.uri).setMediaId(it.id.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build())
                    .build()
            }, startIndex.coerceIn(0, list.lastIndex), 0L)
            mc.prepare()
            mc.play()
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
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build())
                    .build()
            }, if (savedIdx >= 0) savedIdx else 0, if (savedIdx >= 0) saved!!.second else 0L)
            mc.prepare()
            if (savedIdx >= 0) {
                currentId = saved!!.first
                positionMs = saved.second
                durationMs = found[savedIdx].durationMs
            }
        } else if (reset && mc.mediaItemCount == 0) {
            mc.setMediaItems(found.map {
                MediaItem.Builder().setUri(it.uri).setMediaId(it.id.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build())
                    .build()
            })
            mc.prepare()
        }
    }

    fun cycleSpeed() {
        val next = SPEED_OPTIONS[(SPEED_OPTIONS.indexOf(playbackSpeed) + 1) % SPEED_OPTIONS.size]
        playbackSpeed = next
        controller?.setPlaybackSpeed(next)
    }

    val writePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val pair = pendingRename; pendingRename = null
        if (res.resultCode == Activity.RESULT_OK && pair != null) {
            val ok = runCatching { renameAudioFile(context, pair.first, pair.second) }.getOrDefault(false)
            Toast.makeText(context, if (ok) "Renamed" else "Rename failed", Toast.LENGTH_SHORT).show()
            if (ok) scan(reset = false)
        }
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

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var listener: Player.Listener? = null
        future.addListener({
            val mc = future.get()
            controller = mc
            isPlaying = mc.isPlaying
            shuffleOn = mc.shuffleModeEnabled
            repeatMode = mc.repeatMode
            playbackSpeed = mc.playbackParameters.speed
            currentId = mc.currentMediaItem?.mediaId?.toLongOrNull()
            durationMs = mc.duration.coerceAtLeast(0L)
            positionMs = mc.currentPosition.coerceAtLeast(0L)
            listener = object : Player.Listener {
                override fun onIsPlayingChanged(p: Boolean) {
                    isPlaying = p
                    val id = mc.currentMediaItem?.mediaId?.toLongOrNull()
                    if (!p && id != null) saveLastPlayback(context, id, mc.currentPosition)
                }
                override fun onShuffleModeEnabledChanged(s: Boolean) { shuffleOn = s }
                override fun onRepeatModeChanged(m: Int) { repeatMode = m }
                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    val id = item?.mediaId?.toLongOrNull()
                    currentId = id
                    durationMs = mc.duration.coerceAtLeast(0L)
                    positionMs = 0L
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
            listener?.let { controller?.removeListener(it) }
            MediaController.releaseFuture(future)
        }
    }

    LaunchedEffect(hasPerm, controller, includeAllAudio, sortBy) { if (hasPerm) scan(reset = !isPlaying) }
    LaunchedEffect(isPlaying, controller) {
        while (isPlaying) {
            val pos = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            positionMs = pos
            currentId?.let { saveLastPlayback(context, it, pos) }
            delay(1000L)
        }
    }

    val visibleSongs = remember(songs, search) {
        if (search.isBlank()) songs
        else songs.filter { it.title.contains(search, true) || it.artist.contains(search, true) }
    }
    val activeSong = songs.firstOrNull { it.id == currentId }
    val themeIcon = when (themeMode) {
        AppThemeMode.DARK -> Icons.Default.DarkMode
        AppThemeMode.LIGHT -> Icons.Default.LightMode
        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Flowie's MP3", color = palette.textPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                if (hasPerm) {
                    Text("${songs.size} files · ${if (includeAllAudio) "All audio" else "Music"} · ${sortBy.label}", color = palette.textSecondary, fontSize = 11.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidGlassIconButton(themeIcon, "Theme", onCycleTheme, size = 36.dp, iconSize = 18.dp)
                if (hasPerm) {
                    LiquidGlassIconButton(
                        if (includeAllAudio) Icons.Default.LibraryMusic else Icons.Default.MusicNote,
                        "All Audio", { includeAllAudio = !includeAllAudio }, size = 36.dp, iconSize = 18.dp, highlighted = includeAllAudio
                    )
                    Box {
                        LiquidGlassIconButton(Icons.Default.Sort, "Sort", { showSortMenu = true }, size = 36.dp, iconSize = 18.dp)
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            SortBy.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    leadingIcon = { if (sortBy == option) Icon(Icons.Default.Check, null) },
                                    onClick = { sortBy = option; showSortMenu = false }
                                )
                            }
                        }
                    }
                    LiquidGlassIconButton(Icons.Default.Refresh, "Rescan", { scan(reset = false) }, size = 36.dp, iconSize = 18.dp)
                }
            }
        }

        if (!hasPerm) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                LiquidGlassBox(shape = RoundedCornerShape(50), onClick = { permLauncher.launch(reqPerms) }) {
                    Text("Allow Audio Access", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
                }
            }
        } else {
            // Main Content Area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (activeTab == 0) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LiquidGlassBox(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = RoundedCornerShape(50), alpha = 0.09f) {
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
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(visibleSongs, key = { it.id }) { song ->
                                val active = song.id == currentId
                                val isFav = song.id in favoriteIds
                                LiquidGlassBox(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    alpha = if (active) 0.18f else 0.06f,
                                    onClick = {
                                        val idx = visibleSongs.indexOfFirst { it.id == song.id }
                                        if (idx >= 0) setQueueAndPlay(visibleSongs, idx)
                                    },
                                    onLongClick = { actionSheetSong = song }
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.MusicNote, null, tint = if (active) palette.accent else palette.textSecondary, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(song.title, color = if (active) palette.accent else palette.textPrimary, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${song.artist} · ${formatSize(song.sizeBytes)}", color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(Modifier.width(8.dp))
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
                } else {
                    val openPl = playlists.firstOrNull { it.id == openPlaylistId }
                    if (openPlaylistId == null) {
                        YourLibraryView(
                            playlists = playlists,
                            likedCount = favoriteIds.size,
                            onOpenLiked = { openPlaylistId = "LIKED" },
                            onOpenPlaylist = { openPlaylistId = it.id },
                            onCreatePlaylist = { showCreatePlaylist = true }
                        )
                    } else if (openPlaylistId == "LIKED") {
                        val likedSongs = remember(songs, favoriteIds) { songs.filter { it.id in favoriteIds } }
                        PlaylistDetailView(
                            title = "Liked Songs", coverPath = null, isLikedSongs = true,
                            songs = likedSongs, currentId = currentId, favoriteIds = favoriteIds,
                            onBack = { openPlaylistId = null }, onPickCover = {},
                            onPlayAll = { shuf -> setQueueAndPlay(likedSongs, 0, shuf) },
                            onPlaySong = { s -> setQueueAndPlay(likedSongs, likedSongs.indexOfFirst { it.id == s.id }) },
                            onToggleFavorite = { favoriteIds = toggleFavorite(context, favoriteIds, it) },
                            onLongPressSong = { actionSheetSong = it },
                            onAddSongs = {}, onRenamePlaylist = {}, onDeletePlaylist = {}
                        )
                    } else if (openPl != null) {
                        val plSongs = remember(songs, openPl.songIds) { songs.filter { it.id in openPl.songIds } }
                        PlaylistDetailView(
                            title = openPl.name, coverPath = openPl.coverPath, isLikedSongs = false,
                            songs = plSongs, currentId = currentId, favoriteIds = favoriteIds,
                            onBack = { openPlaylistId = null },
                            onPickCover = { coverPickerPlaylistId = openPl.id; coverPickerLauncher.launch("image/*") },
                            onPlayAll = { shuf -> setQueueAndPlay(plSongs, 0, shuf) },
                            onPlaySong = { s -> setQueueAndPlay(plSongs, plSongs.indexOfFirst { it.id == s.id }) },
                            onToggleFavorite = { favoriteIds = toggleFavorite(context, favoriteIds, it) },
                            onLongPressSong = { actionSheetSong = it },
                            onAddSongs = { bulkAddPlaylistId = openPl.id },
                            onRenamePlaylist = { renamePlaylistTarget = openPl },
                            onDeletePlaylist = {
                                playlists = deletePlaylist(context, playlists, openPl.id)
                                openPlaylistId = null
                            }
                        )
                    }
                }
            }

            if (activeSong != null && controller != null) {
                LiquidGlassPlayerBar(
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

            // Bottom Glass Navigation Bar (Songs | Library)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassBox(modifier = Modifier.weight(1f), shape = RoundedCornerShape(50), alpha = if (activeTab == 0) 0.22f else 0.08f, onClick = { activeTab = 0 }) {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MusicNote, null, tint = if (activeTab == 0) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Songs", color = if (activeTab == 0) palette.accent else palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                LiquidGlassBox(modifier = Modifier.weight(1f), shape = RoundedCornerShape(50), alpha = if (activeTab == 1) 0.22f else 0.08f, onClick = { activeTab = 1 }) {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LibraryMusic, null, tint = if (activeTab == 1) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Library", color = if (activeTab == 1) palette.accent else palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    // Dialogs & Sheets
    actionSheetSong?.let { song ->
        SongActionsSheet(
            song = song,
            onDismiss = { actionSheetSong = null },
            onAddToPlaylist = { songPlaylistDialogTarget = song; actionSheetSong = null },
            onShare = { actionSheetSong = null; shareAudioFile(context, song) },
            onRename = { renameSong = song; actionSheetSong = null },
            onShowInfo = { infoSong = song; actionSheetSong = null }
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
        val pl = playlists.firstOrNull { it.id == plId }
        if (pl != null) {
            BulkAddSongsDialog(
                allSongs = songs, selectedIds = pl.songIds,
                onToggleSong = { songId -> playlists = toggleSongInPlaylist(context, playlists, plId, songId) },
                onDismiss = { bulkAddPlaylistId = null }
            )
        }
    }

    songPlaylistDialogTarget?.let { song ->
        AlertDialog(
            onDismissRequest = { songPlaylistDialogTarget = null },
            title = { Text("Add to Playlist", maxLines = 1) },
            text = {
                if (playlists.isEmpty()) Text("No playlists yet. Tap '+ New' to create one.")
                else LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        val checked = song.id in pl.songIds
                        Row(modifier = Modifier.fillMaxWidth().clickable { playlists = toggleSongInPlaylist(context, playlists, pl.id, song.id) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, onCheckedChange = { playlists = toggleSongInPlaylist(context, playlists, pl.id, song.id) })
                            Spacer(Modifier.width(8.dp))
                            Text("${pl.name} (${pl.songIds.size})")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCreatePlaylist = true }) { Text("+ New") } },
            dismissButton = { TextButton(onClick = { songPlaylistDialogTarget = null }) { Text("Done") } }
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

@Composable
private fun LiquidGlassPlayerBar(
    song: LocalSong, isPlaying: Boolean, shuffleOn: Boolean, repeatMode: Int,
    playbackSpeed: Float, positionMs: Long, durationMs: Long,
    onExpand: () -> Unit, onSeek: (Long) -> Unit, onPlayPause: () -> Unit,
    onPrev: () -> Unit, onNext: () -> Unit, onShuffle: () -> Unit,
    onCycleSpeed: () -> Unit, onRepeat: () -> Unit
) {
    val palette = LocalGlassPalette.current
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shownPos = if (dragging) (dragFrac * durationMs).toLong() else positionMs
    val remainingMs = (durationMs - shownPos).coerceAtLeast(0L)

    LiquidGlassBox(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), shape = RoundedCornerShape(28.dp), alpha = 0.14f, onClick = onExpand) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LiquidGlassBox(shape = RoundedCornerShape(50), alpha = if (playbackSpeed != 1.0f) 0.25f else 0.10f, onClick = onCycleSpeed) {
                    Text(formatSpeed(playbackSpeed), color = if (playbackSpeed != 1.0f) palette.accent else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            Slider(
                value = value,
                onValueChange = { dragging = true; dragFrac = it },
                onValueChangeFinished = { onSeek((dragFrac * durationMs).toLong()); dragging = false },
                colors = SliderDefaults.colors(thumbColor = palette.textPrimary, activeTrackColor = palette.accent, inactiveTrackColor = palette.textSecondary.copy(0.22f))
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(formatTime(shownPos), color = palette.textSecondary, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconButton(Icons.Default.Shuffle, "Shuffle", onShuffle, size = 36.dp, iconSize = 17.dp, highlighted = shuffleOn)
                    LiquidGlassIconButton(Icons.Default.SkipPrevious, "Previous", onPrev, size = 40.dp, iconSize = 21.dp)
                    LiquidGlassIconButton(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", onPlayPause, size = 50.dp, iconSize = 26.dp, highlighted = true)
                    LiquidGlassIconButton(Icons.Default.SkipNext, "Next", onNext, size = 40.dp, iconSize = 21.dp)
                    LiquidGlassIconButton(if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat", onRepeat, size = 36.dp, iconSize = 17.dp, highlighted = repeatMode != Player.REPEAT_MODE_OFF)
                }
                Text("-${formatTime(remainingMs)}", color = palette.textSecondary, fontSize = 11.sp)
            }
        }
    }
}

     

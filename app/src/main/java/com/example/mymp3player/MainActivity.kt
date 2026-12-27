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
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Mp3PlayerScreen()
            }
        }
    }
}

@Composable
fun Mp3PlayerScreen() {
    val context = LocalContext.current
    val audioPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else Manifest.permission.READ_EXTERNAL_STORAGE
    val reqPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        } else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    var hasPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPerm) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { hasPerm = it[audioPerm] == true }

    var songs by remember { mutableStateOf<List<LocalSong>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var includeAllAudio by remember { mutableStateOf(false) }
    var showFavoritesOnly by remember { mutableStateOf(false) }
    var favoriteIds by remember { mutableStateOf(loadFavorites(context)) }
    var sortBy by remember { mutableStateOf(SortBy.NAME) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showExpandedPlayer by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var infoSong by remember { mutableStateOf<LocalSong?>(null) }
    var renameSong by remember { mutableStateOf<LocalSong?>(null) }
    var pendingRename by remember { mutableStateOf<Pair<LocalSong, String>?>(null) }

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var currentId by remember { mutableStateOf<Long?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffleOn by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    fun scan(reset: Boolean = false) {
        val found = scanDeviceAudio(context, includeAllAudio, sortBy)
        songs = found
        controller?.let { mc ->
            if ((mc.mediaItemCount == 0 || reset) && found.isNotEmpty()) {
                mc.setMediaItems(found.map {
                    MediaItem.Builder().setUri(it.uri).setMediaId(it.id.toString())
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build())
                        .build()
                })
                mc.prepare()
            }
        }
    }

    fun cycleSpeed() {
        val idx = SPEED_OPTIONS.indexOf(playbackSpeed)
        val next = SPEED_OPTIONS[(idx + 1) % SPEED_OPTIONS.size]
        playbackSpeed = next
        controller?.setPlaybackSpeed(next)
    }

    val writePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val pair = pendingRename
        pendingRename = null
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
            } else {
                Toast.makeText(context, "Permission denied to rename", Toast.LENGTH_SHORT).show()
            }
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
                override fun onIsPlayingChanged(p: Boolean) { isPlaying = p }
                override fun onShuffleModeEnabledChanged(s: Boolean) { shuffleOn = s }
                override fun onRepeatModeChanged(m: Int) { repeatMode = m }
                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    currentId = item?.mediaId?.toLongOrNull()
                    durationMs = mc.duration.coerceAtLeast(0L)
                    positionMs = 0L
                }
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) durationMs = mc.duration.coerceAtLeast(0L)
                }
            }
            mc.addListener(listener!!)
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            listener?.let { controller?.removeListener(it) }
            MediaController.releaseFuture(future)
        }
    }

    LaunchedEffect(hasPerm, controller, includeAllAudio, sortBy) {
        if (hasPerm) scan(reset = !isPlaying)
    }
    LaunchedEffect(isPlaying, controller) {
        while (isPlaying) {
            positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            delay(500L)
        }
    }

    val visibleSongs = remember(songs, search, showFavoritesOnly, favoriteIds) {
        songs.filter { song ->
            val matchesFav = !showFavoritesOnly || song.id in favoriteIds
            val matchesSearch = search.isBlank() || song.title.contains(search, true) || song.artist.contains(search, true)
            matchesFav && matchesSearch
        }
    }
    val activeSong = songs.firstOrNull { it.id == currentId }

    LiquidGlassBackground {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MP3 Player", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (hasPerm) {
                        val modeText = if (showFavoritesOnly) "Starred" else if (includeAllAudio) "All audio" else "Music"
                        Text("${visibleSongs.size} files · $modeText · ${sortBy.label}", color = Color.White.copy(0.6f), fontSize = 11.sp)
                    }
                }
                if (hasPerm) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiquidGlassIconButton(
                            if (showFavoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            "Favorites",
                            { showFavoritesOnly = !showFavoritesOnly },
                            size = 36.dp,
                            iconSize = 18.dp,
                            highlighted = showFavoritesOnly
                        )
                        LiquidGlassIconButton(
                            if (includeAllAudio) Icons.Default.LibraryMusic else Icons.Default.MusicNote,
                            "Toggle All Audio",
                            { includeAllAudio = !includeAllAudio },
                            size = 36.dp,
                            iconSize = 18.dp,
                            highlighted = includeAllAudio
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
                        LiquidGlassIconButton(Icons.Default.Refresh, "Rescan", { scan(reset = !isPlaying) }, size = 36.dp, iconSize = 18.dp)
                    }
                }
            }

            if (!hasPerm) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LiquidGlassBox(
                        modifier = Modifier.clickable { permLauncher.launch(reqPerms) }.padding(horizontal = 24.dp, vertical = 14.dp),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Allow Audio Access", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                LiquidGlassBox(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(50),
                    alpha = 0.09f
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Search, null, tint = Color.White.copy(0.65f), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (search.isEmpty()) Text("Search songs or artists...", color = Color.White.copy(0.5f), fontSize = 14.sp)
                            BasicTextField(
                                value = search,
                                onValueChange = { search = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleSongs, key = { it.id }) { song ->
                        val active = song.id == currentId
                        val isFav = song.id in favoriteIds
                        LiquidGlassBox(
                            modifier = Modifier.fillMaxWidth().clickable {
                                val idx = songs.indexOfFirst { it.id == song.id }
                                if (idx >= 0) { controller?.seekTo(idx, 0L); controller?.play() }
                            },
                            shape = RoundedCornerShape(18.dp),
                            alpha = if (active) 0.18f else 0.06f
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.MusicNote, null,
                                    tint = if (active) Color(0xFF67E8F9) else Color.White.copy(0.65f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        color = if (active) Color(0xFF67E8F9) else Color.White,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${song.artist} · ${formatSize(song.sizeBytes)}",
                                        color = Color.White.copy(0.55f), fontSize = 11.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(formatTime(song.durationMs), color = Color.White.copy(0.65f), fontSize = 11.sp)
                                IconButton(
                                    onClick = { favoriteIds = toggleFavorite(context, favoriteIds, song.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        "Favorite",
                                        tint = if (isFav) Color(0xFFFF6B8A) else Color.White.copy(0.5f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = { infoSong = song }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.MoreVert, "Info", tint = Color.White.copy(0.65f), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                if (activeSong != null && controller != null) {
                    LiquidGlassPlayerBar(
                        song = activeSong,
                        isPlaying = isPlaying,
                        shuffleOn = shuffleOn,
                        repeatMode = repeatMode,
                        playbackSpeed = playbackSpeed,
                        positionMs = positionMs,
                        durationMs = if (durationMs > 0L) durationMs else activeSong.durationMs,
                        onExpand = { showExpandedPlayer = true },
                        onSeek = { positionMs = it; controller?.seekTo(it) },
                        onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                        onPrev = { controller?.seekToPrevious() },
                        onNext = { controller?.seekToNext() },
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
            }
        }
    }

    if (showExpandedPlayer && activeSong != null && controller != null) {
        ExpandedNowPlayingSheet(
            song = activeSong,
            isPlaying = isPlaying,
            isFavorite = activeSong.id in favoriteIds,
            shuffleOn = shuffleOn,
            repeatMode = repeatMode,
            playbackSpeed = playbackSpeed,
            positionMs = positionMs,
            durationMs = if (durationMs > 0L) durationMs else activeSong.durationMs,
            onDismiss = { showExpandedPlayer = false },
            onSeek = { positionMs = it; controller?.seekTo(it) },
            onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
            onPrev = { controller?.seekToPrevious() },
            onNext = { controller?.seekToNext() },
            onShuffle = { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } },
            onToggleFavorite = { favoriteIds = toggleFavorite(context, favoriteIds, activeSong.id) },
            onCycleSpeed = { cycleSpeed() },
            onRepeat = {
                controller?.let { mc ->
                    mc.repeatMode = when (mc.repeatMode) {
                                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            }
        )
    }

    infoSong?.let { song ->
        AlertDialog(
            onDismissRequest = { infoSong = null },
            title = { Text("Audio Info", maxLines = 1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Name: ${song.displayName}")
                    Text("Title: ${song.title}")
                    Text("Size: ${formatSize(song.sizeBytes)}")
                    Text("Duration: ${formatTime(song.durationMs)}")
                    Text("Date: ${formatDate(song.dateAddedSec)}")
                    Text("Folder: ${song.relativePath}")
                }
            },
            confirmButton = {
                TextButton(onClick = { renameSong = song; infoSong = null }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { infoSong = null }) { Text("Close") }
            }
        )
    }

    renameSong?.let { song ->
        var text by remember(song.id) { mutableStateOf(song.displayName.substringBeforeLast(".")) }
        AlertDialog(
            onDismissRequest = { renameSong = null },
            title = { Text("Rename Audio") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    singleLine = true, label = { Text("New file name") }
                )
            },
            confirmButton = {
                TextButton(onClick = { tryRename(song, text); renameSong = null }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameSong = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LiquidGlassPlayerBar(
    song: LocalSong,
    isPlaying: Boolean,
    shuffleOn: Boolean,
    repeatMode: Int,
    playbackSpeed: Float,
    positionMs: Long,
    durationMs: Long,
    onExpand: () -> Unit,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onCycleSpeed: () -> Unit,
    onRepeat: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shownPos = if (dragging) (dragFrac * durationMs).toLong() else positionMs
    val remainingMs = (durationMs - shownPos).coerceAtLeast(0L)

    LiquidGlassBox(
        modifier = Modifier.fillMaxWidth().padding(14.dp).clickable(onClick = onExpand),
        shape = RoundedCornerShape(30.dp),
        alpha = 0.14f
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = Color.White.copy(0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LiquidGlassBox(
                    modifier = Modifier.clickable(onClick = onCycleSpeed),
                    shape = RoundedCornerShape(50),
                    alpha = if (playbackSpeed != 1.0f) 0.25f else 0.10f
                ) {
                    Text(
                        text = formatSpeed(playbackSpeed),
                        color = if (playbackSpeed != 1.0f) Color(0xFF67E8F9) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Slider(
                value = value,
                onValueChange = { dragging = true; dragFrac = it },
                onValueChangeFinished = { onSeek((dragFrac * durationMs).toLong()); dragging = false },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White.copy(0.9f),
                    inactiveTrackColor = Color.White.copy(0.22f)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formatTime(shownPos), color = Color.White.copy(0.7f), fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconButton(Icons.Default.Shuffle, "Shuffle", onShuffle, size = 38.dp, iconSize = 18.dp, highlighted = shuffleOn)
                    LiquidGlassIconButton(Icons.Default.SkipPrevious, "Previous", onPrev, size = 42.dp, iconSize = 22.dp)
                    LiquidGlassIconButton(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        "Play/Pause", onPlayPause, size = 54.dp, iconSize = 28.dp, highlighted = true
                    )
                    LiquidGlassIconButton(Icons.Default.SkipNext, "Next", onNext, size = 42.dp, iconSize = 22.dp)
                    LiquidGlassIconButton(
                        if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        "Repeat", onRepeat, size = 38.dp, iconSize = 18.dp, highlighted = repeatMode != Player.REPEAT_MODE_OFF
                    )
                }
                Text("-${formatTime(remainingMs)}", color = Color.White.copy(0.7f), fontSize = 11.sp)
            }
        }
    }
}


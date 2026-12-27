package com.example.mymp3player

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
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
import java.util.Locale

data class LocalSong(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val uri: Uri
)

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
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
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
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var currentId by remember { mutableStateOf<Long?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffleOn by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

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

    fun scan(reset: Boolean = false) {
        val found = scanDeviceMusic(context)
        songs = found
        controller?.let { mc ->
            if ((mc.mediaItemCount == 0 || reset) && found.isNotEmpty()) {
                mc.setMediaItems(found.map { it.toMediaItem() })
                mc.prepare()
            }
        }
    }

    LaunchedEffect(hasPerm, controller) { if (hasPerm) scan(false) }
    LaunchedEffect(isPlaying, controller) {
        while (isPlaying) {
            positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            delay(500L)
        }
    }

    val visibleSongs = remember(songs, search) {
        if (search.isBlank()) songs
        else songs.filter { it.title.contains(search, true) || it.artist.contains(search, true) }
    }
    val activeSong = songs.firstOrNull { it.id == currentId }

    LiquidGlassBackground {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("MP3 Player", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    if (hasPerm) {
                        Text("${songs.size} local files", color = Color.White.copy(0.6f), fontSize = 12.sp)
                    }
                }
                if (hasPerm) {
                    LiquidGlassIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Rescan",
                        onClick = { scan(reset = !isPlaying) },
                        size = 40.dp
                    )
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
                // Floating Liquid Glass Search Pill
                LiquidGlassBox(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(50),
                    alpha = 0.09f
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Search, null, tint = Color.White.copy(0.65f), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (search.isEmpty()) {
                                Text("Search songs or artists...", color = Color.White.copy(0.5f), fontSize = 15.sp)
                            }
                            BasicTextField(
                                value = search,
                                onValueChange = { search = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Song list
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleSongs, key = { it.id }) { song ->
                        val active = song.id == currentId
                        LiquidGlassBox(
                            modifier = Modifier.fillMaxWidth().clickable {
                                val idx = songs.indexOfFirst { it.id == song.id }
                                if (idx >= 0) {
                                    controller?.seekTo(idx, 0L)
                                    controller?.play()
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            alpha = if (active) 0.18f else 0.06f
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.MusicNote,
                                    null,
                                    tint = if (active) Color(0xFF67E8F9) else Color.White.copy(0.65f),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        color = if (active) Color(0xFF67E8F9) else Color.White,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        song.artist,
                                        color = Color.White.copy(0.6f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(formatTime(song.durationMs), color = Color.White.copy(0.6f), fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Floating Liquid Glass Bottom Player
                if (activeSong != null && controller != null) {
                    LiquidGlassPlayerBar(
                        song = activeSong,
                        isPlaying = isPlaying,
                        shuffleOn = shuffleOn,
                        repeatMode = repeatMode,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onSeek = { positionMs = it; controller?.seekTo(it) },
                        onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                        onPrev = { controller?.seekToPrevious() },
                        onNext = { controller?.seekToNext() },
                        onShuffle = { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } },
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
}

@Composable
private fun LiquidGlassPlayerBar(
    song: LocalSong,
    isPlaying: Boolean,
    shuffleOn: Boolean,
    repeatMode: Int,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    LiquidGlassBox(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        shape = RoundedCornerShape(30.dp),
        alpha = 0.14f
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(song.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Color.White.copy(0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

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
                Text(formatTime(if (dragging) (dragFrac * durationMs).toLong() else positionMs), color = Color.White.copy(0.7f), fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconButton(Icons.Default.Shuffle, "Shuffle", onShuffle, size = 38.dp, iconSize = 18.dp, highlighted = shuffleOn)
                    LiquidGlassIconButton(Icons.Default.SkipPrevious, "Previous", onPrev, size = 42.dp, iconSize = 22.dp)
                    LiquidGlassIconButton(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        "Play/Pause",
                        onPlayPause,
                        size = 54.dp,
                        iconSize = 28.dp,
                        highlighted = true
                    )
                    LiquidGlassIconButton(Icons.Default.SkipNext, "Next", onNext, size = 42.dp, iconSize = 22.dp)
                    LiquidGlassIconButton(
                        if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        "Repeat",
                        onRepeat,
                        size = 38.dp,
                        iconSize = 18.dp,
                        highlighted = repeatMode != Player.REPEAT_MODE_OFF
                    )
                }
                Text(formatTime(durationMs), color = Color.White.copy(0.7f), fontSize = 11.sp)
            }
        }
    }
}

private fun LocalSong.toMediaItem(): MediaItem =
    MediaItem.Builder().setUri(uri).setMediaId(id.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).build()).build()

private fun scanDeviceMusic(context: Context): List<LocalSong> {
    val list = mutableListOf<LocalSong>()
    val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION)
    val sel = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 5000"
    context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, sel, null, "${MediaStore.Audio.Media.TITLE} ASC")?.use { c ->
        val idI = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val tI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val aI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val dI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        while (c.moveToNext()) {
            val id = c.getLong(idI)
            val rawA = c.getString(aI)
            list.add(
                LocalSong(
                    id = id,
                    title = c.getString(tI) ?: "Unknown Title",
                    artist = if (rawA.isNullOrBlank() || rawA == "<unknown>") "Unknown Artist" else rawA,
                    durationMs = c.getLong(dI).coerceAtLeast(0L),
                    uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                )
            )
        }
    }
    return list
}

private fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60)
}

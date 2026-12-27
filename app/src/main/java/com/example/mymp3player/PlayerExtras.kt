package com.example.mymp3player

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player

private const val PREFS_NAME = "mp3_player_prefs"
private const val KEY_FAVORITES = "favorite_song_ids"

val SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

fun loadFavorites(context: Context): Set<Long> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return prefs.getStringSet(KEY_FAVORITES, emptySet())
        ?.mapNotNull { it.toLongOrNull() }
        ?.toSet()
        ?: emptySet()
}

fun toggleFavorite(context: Context, current: Set<Long>, songId: Long): Set<Long> {
    val updated = if (songId in current) current - songId else current + songId
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putStringSet(KEY_FAVORITES, updated.map { it.toString() }.toSet())
        .apply()
    return updated
}

fun pruneDeletedFavorites(context: Context, current: Set<Long>, deletedIds: Set<Long>): Set<Long> {
    if (deletedIds.isEmpty()) return current
    val updated = current - deletedIds
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putStringSet(KEY_FAVORITES, updated.map { it.toString() }.toSet())
        .apply()
    return updated
}

fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(
    song: LocalSong,
    onDismiss: () -> Unit,
    onSelectMultiple: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onShowInfo: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.sheetBg,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.textSecondary.copy(0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassBox(modifier = Modifier.size(46.dp), shape = RoundedCornerShape(14.dp), alpha = 0.14f) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MusicNote, null, tint = palette.accent, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${song.artist} · ${formatTime(song.durationMs)} · ${formatSize(song.sizeBytes)}",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            ActionSheetRow(Icons.Default.CheckCircle, "Select Multiple", onSelectMultiple)
            ActionSheetRow(Icons.Default.PlaylistAdd, "Add to Playlist", onAddToPlaylist)
            ActionSheetRow(Icons.Default.Share, "Share Audio", onShare)
            ActionSheetRow(Icons.Default.Edit, "Rename File", onRename)
            ActionSheetRow(Icons.Default.Info, "File Info", onShowInfo)
            ActionSheetRow(Icons.Default.Delete, "Delete File", onDelete, tint = Color(0xFFFF6B8A))
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color? = null
) {
    val palette = LocalGlassPalette.current
    val resolvedTint = tint ?: palette.accent
    LiquidGlassBox(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        alpha = 0.09f,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = resolvedTint, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                label,
                color = tint ?: palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandedNowPlayingSheet(
    song: LocalSong,
    isPlaying: Boolean,
    isFavorite: Boolean,
    shuffleOn: Boolean,
    repeatMode: Int,
    playbackSpeed: Float,
    positionMs: Long,
    durationMs: Long,
    onDismiss: () -> Unit,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCycleSpeed: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shownPos = if (dragging) (dragFrac * durationMs).toLong() else positionMs
    val remainingMs = (durationMs - shownPos).coerceAtLeast(0L)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.sheetBg,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.textSecondary.copy(0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LiquidGlassBox(modifier = Modifier.size(220.dp), shape = RoundedCornerShape(32.dp), alpha = 0.14f) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MusicNote, null, tint = palette.accent, modifier = Modifier.size(90.dp))
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(song.title, color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text("${song.artist} · ${formatSize(song.sizeBytes)}", color = palette.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassBox(shape = RoundedCornerShape(50), alpha = if (isFavorite) 0.22f else 0.08f, onClick = onToggleFavorite) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite", tint = if (isFavorite) Color(0xFFFF6B8A) else palette.textPrimary, modifier = Modifier.size(18.dp))
                        Text(if (isFavorite) "Liked" else "Like", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                LiquidGlassBox(shape = RoundedCornerShape(50), alpha = if (playbackSpeed != 1.0f) 0.22f else 0.08f, onClick = onCycleSpeed) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Speed, "Speed", tint = if (playbackSpeed != 1.0f) palette.accent else palette.textPrimary, modifier = Modifier.size(18.dp))
                        Text(formatSpeed(playbackSpeed), color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Slider(
                value = value,
                onValueChange = { dragging = true; dragFrac = it },
                onValueChangeFinished = { onSeek((dragFrac * durationMs).toLong()); dragging = false },
                colors = SliderDefaults.colors(
                    thumbColor = palette.textPrimary,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.textSecondary.copy(0.25f)
                )
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(shownPos), color = palette.textSecondary, fontSize = 12.sp)
                Text("-${formatTime(remainingMs)}", color = palette.textSecondary, fontSize = 12.sp)
            }

            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassIconButton(Icons.Default.Shuffle, "Shuffle", onShuffle, size = 44.dp, iconSize = 20.dp, highlighted = shuffleOn)
                LiquidGlassIconButton(Icons.Default.SkipPrevious, "Previous", onPrev, size = 52.dp, iconSize = 26.dp)
                LiquidGlassIconButton(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", onPlayPause, size = 68.dp, iconSize = 36.dp, highlighted = true)
                LiquidGlassIconButton(Icons.Default.SkipNext, "Next", onNext, size = 52.dp, iconSize = 26.dp)
                LiquidGlassIconButton(if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat", onRepeat, size = 44.dp, iconSize = 20.dp, highlighted = repeatMode != Player.REPEAT_MODE_OFF)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

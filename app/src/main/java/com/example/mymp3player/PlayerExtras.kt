package com.example.mymp3player

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shownPos = if (dragging) (dragFrac * durationMs).toLong() else positionMs
    val remainingMs = (durationMs - shownPos).coerceAtLeast(0L)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0B1022),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(0.35f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Big Liquid Glass Cover Art Card
            LiquidGlassBox(
                modifier = Modifier.size(230.dp),
                shape = RoundedCornerShape(32.dp),
                alpha = 0.14f
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFF67E8F9),
                        modifier = Modifier.size(96.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(
                text = song.title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${song.artist} · ${formatSize(song.sizeBytes)}",
                color = Color.White.copy(0.65f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(16.dp))

            // Favorite & Speed Pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassBox(
                    modifier = Modifier.clickable(onClick = onToggleFavorite),
                    shape = RoundedCornerShape(50),
                    alpha = if (isFavorite) 0.22f else 0.08f
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) Color(0xFFFF6B8A) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isFavorite) "Starred" else "Star",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                LiquidGlassBox(
                    modifier = Modifier.clickable(onClick = onCycleSpeed),
                    shape = RoundedCornerShape(50),
                    alpha = if (playbackSpeed != 1.0f) 0.22f else 0.08f
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = "Playback Speed",
                            tint = if (playbackSpeed != 1.0f) Color(0xFF67E8F9) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = formatSpeed(playbackSpeed),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Slider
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(shownPos), color = Color.White.copy(0.7f), fontSize = 12.sp)
                Text("-${formatTime(remainingMs)}", color = Color.White.copy(0.7f), fontSize = 12.sp)
            }

            Spacer(Modifier.height(14.dp))

            // Big Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(Icons.Default.Shuffle, "Shuffle", onShuffle, size = 44.dp, iconSize = 20.dp, highlighted = shuffleOn)
                LiquidGlassIconButton(Icons.Default.SkipPrevious, "Previous", onPrev, size = 52.dp, iconSize = 26.dp)
                LiquidGlassIconButton(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    "Play/Pause",
                    onPlayPause,
                    size = 68.dp,
                    iconSize = 36.dp,
                    highlighted = true
                )
                LiquidGlassIconButton(Icons.Default.SkipNext, "Next", onNext, size = 52.dp, iconSize = 26.dp)
                LiquidGlassIconButton(
                    if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    "Repeat",
                    onRepeat,
                    size = 44.dp,
                    iconSize = 20.dp,
                    highlighted = repeatMode != Player.REPEAT_MODE_OFF
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

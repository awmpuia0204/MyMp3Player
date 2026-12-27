package com.example.mymp3player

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player

@Composable
fun FloatingTopBar(
    songCount: Int,
    hasPerm: Boolean,
    includeAllAudio: Boolean,
    sortBy: SortBy,
    themeMode: AppThemeMode,
    showSortMenu: Boolean,
    onCycleTheme: () -> Unit,
    onToggleAllAudio: () -> Unit,
    onOpenSortMenu: () -> Unit,
    onDismissSortMenu: () -> Unit,
    onSelectSort: (SortBy) -> Unit,
    onRescan: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val themeIcon = when (themeMode) {
        AppThemeMode.DARK -> Icons.Default.DarkMode
        AppThemeMode.LIGHT -> Icons.Default.LightMode
        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
    }

    FloatingLiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        blurRadius = 12.dp,
        refraction = 30.dp,
        dispersion = 0.dp,
        bezel = 24.dp,
        tintAlpha = 0.08f,
        elevation = 10.dp,
        magnify = 0.05f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Flowie's MP3",
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasPerm) {
                    Text(
                        "$songCount files · ${if (includeAllAudio) "All audio" else "Music"} · ${sortBy.label}",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidGlassIconButton(themeIcon, "Theme", onCycleTheme, size = 34.dp, iconSize = 17.dp)
                if (hasPerm) {
                    LiquidGlassIconButton(
                        if (includeAllAudio) Icons.Default.LibraryMusic else Icons.Default.MusicNote,
                        "All Audio",
                        onToggleAllAudio,
                        size = 34.dp,
                        iconSize = 17.dp,
                        highlighted = includeAllAudio
                    )
                    Box {
                        LiquidGlassIconButton(Icons.Default.Sort, "Sort", onOpenSortMenu, size = 34.dp, iconSize = 17.dp)
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = onDismissSortMenu) {
                            SortBy.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    leadingIcon = { if (sortBy == option) Icon(Icons.Default.Check, null) },
                                    onClick = { onSelectSort(option) }
                                )
                            }
                        }
                    }
                    LiquidGlassIconButton(Icons.Default.Refresh, "Rescan", onRescan, size = 34.dp, iconSize = 17.dp)
                }
            }
        }
    }
}

@Composable
fun FloatingSelectionTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onCancel: () -> Unit,
    onToggleSelectAll: () -> Unit
) {
    val palette = LocalGlassPalette.current
    FloatingLiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        blurRadius = 12.dp,
        refraction = 32.dp,
        dispersion = 0.dp,
        bezel = 24.dp,
        tintAlpha = 0.12f,
        elevation = 12.dp,
        highlighted = true,
        magnify = 0.055f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidGlassIconButton(Icons.Default.Close, "Cancel Selection", onCancel, size = 36.dp, iconSize = 18.dp)
                Text(
                    "$selectedCount selected",
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            LiquidGlassBox(
                shape = RoundedCornerShape(50),
                alpha = if (allSelected) 0.24f else 0.12f,
                onClick = onToggleSelectAll
            ) {
                Text(
                    if (allSelected) "Clear All" else "Select All",
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun FloatingSelectionActionBar(
    enabled: Boolean,
    canRemove: Boolean,
    onAddToPlaylist: () -> Unit,
    onRemove: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalGlassPalette.current
    FloatingLiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        pill = true,
        blurRadius = 12.dp,
        refraction = 34.dp,
        dispersion = 0.dp,
        bezel = 26.dp,
        tintAlpha = 0.10f,
        elevation = 16.dp,
        magnify = 0.06f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SelectionActionItem(
                icon = Icons.Default.PlaylistAdd,
                label = "Playlist",
                tint = if (enabled) palette.accent else palette.textSecondary.copy(0.45f),
                enabled = enabled,
                onClick = onAddToPlaylist
            )
            if (canRemove) {
                SelectionActionItem(
                    icon = Icons.Default.RemoveCircleOutline,
                    label = "Remove",
                    tint = if (enabled) palette.textPrimary else palette.textSecondary.copy(0.45f),
                    enabled = enabled,
                    onClick = onRemove
                )
            }
            SelectionActionItem(
                icon = Icons.Default.Delete,
                label = "Delete",
                tint = if (enabled) Color(0xFFFF6B8A) else palette.textSecondary.copy(0.45f),
                enabled = enabled,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun SelectionActionItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun FloatingNavBar(
    activeTab: Int,
    onSelectTab: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FloatingNavItem(
            modifier = Modifier.weight(1f),
            icon = Icons.Default.MusicNote,
            label = "Songs",
            selected = activeTab == 0,
            onClick = { onSelectTab(0) }
        )
        FloatingNavItem(
            modifier = Modifier.weight(1f),
            icon = Icons.Default.LibraryMusic,
            label = "Library",
            selected = activeTab == 1,
            onClick = { onSelectTab(1) }
        )
    }
}

@Composable
private fun FloatingNavItem(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    FloatingLiquidGlass(
        modifier = modifier,
        pill = true,
        blurRadius = 12.dp,
        refraction = 34.dp,
        dispersion = 0.dp,
        bezel = 26.dp,
        tintAlpha = if (selected) 0.14f else 0.07f,
        elevation = 14.dp,
        highlighted = selected,
        magnify = 0.06f,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = if (selected) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                color = if (selected) palette.accent else palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun FloatingLiquidGlassPlayerBar(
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
    val palette = LocalGlassPalette.current
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shownPos = if (dragging) (dragFrac * durationMs).toLong() else positionMs
    val remainingMs = (durationMs - shownPos).coerceAtLeast(0L)

    FloatingLiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 30.dp,
        blurRadius = 14.dp,
        refraction = 36.dp,
        dispersion = 0.dp,
        bezel = 30.dp,
        tintAlpha = 0.09f,
        elevation = 18.dp,
        magnify = 0.065f,
        onClick = onExpand
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                LiquidGlassBox(
                    shape = RoundedCornerShape(50),
                    alpha = if (playbackSpeed != 1.0f) 0.25f else 0.12f,
                    onClick = onCycleSpeed
                ) {
                    Text(
                        formatSpeed(playbackSpeed),
                        color = if (playbackSpeed != 1.0f) palette.accent else palette.textPrimary,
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
                    thumbColor = palette.textPrimary,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.textSecondary.copy(0.28f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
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

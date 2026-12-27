package com.example.mymp3player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun YourLibraryView(
    playlists: List<UserPlaylist>,
    likedCount: Int,
    onOpenLiked: () -> Unit,
    onOpenPlaylist: (UserPlaylist) -> Unit,
    onCreatePlaylist: () -> Unit
) {
    val palette = LocalGlassPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Your Library", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                LiquidGlassBox(
                    shape = RoundedCornerShape(50),
                    alpha = 0.14f,
                    onClick = onCreatePlaylist
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Add, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Text("New Playlist", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Liked Songs pinned at top
        item {
            LiquidGlassBox(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                alpha = 0.10f,
                onClick = onOpenLiked
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlaylistCoverArt(coverPath = null, isLikedSongs = true, size = 58.dp, cornerRadius = 12.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Liked Songs", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Playlist · $likedCount songs", color = palette.textSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = palette.textSecondary)
                }
            }
        }

        // Custom Playlists
        items(playlists, key = { it.id }) { pl ->
            LiquidGlassBox(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                alpha = 0.08f,
                onClick = { onOpenPlaylist(pl) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlaylistCoverArt(coverPath = pl.coverPath, isLikedSongs = false, size = 58.dp, cornerRadius = 12.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Playlist · ${pl.songIds.size} songs", color = palette.textSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
fun PlaylistDetailView(
    title: String,
    coverPath: String?,
    isLikedSongs: Boolean,
    songs: List<LocalSong>,
    currentId: Long?,
    favoriteIds: Set<Long>,
    onBack: () -> Unit,
    onPickCover: () -> Unit,
    onPlayAll: (shuffle: Boolean) -> Unit,
    onPlaySong: (LocalSong) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenInfo: (LocalSong) -> Unit,
    onAddSongs: () -> Unit,
    onRenamePlaylist: () -> Unit,
    onDeletePlaylist: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val totalMs = remember(songs) { songs.sumOf { it.durationMs } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                LiquidGlassIconButton(Icons.Default.ArrowBack, "Back", onBack, size = 38.dp, iconSize = 20.dp)
                Spacer(Modifier.height(10.dp))

                // Centered Cover Art (tap to change on custom playlists)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(modifier = if (!isLikedSongs) Modifier.clickable(onClick = onPickCover) else Modifier) {
                        PlaylistCoverArt(coverPath = coverPath, isLikedSongs = isLikedSongs, size = 200.dp, cornerRadius = 22.dp)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = palette.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${songs.size} songs · ${formatTotalDuration(totalMs)}",
                            color = palette.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiquidGlassIconButton(Icons.Default.Shuffle, "Shuffle Play", { onPlayAll(true) }, size = 42.dp, iconSize = 20.dp)
                        LiquidGlassIconButton(Icons.Default.PlayArrow, "Play All", { onPlayAll(false) }, size = 54.dp, iconSize = 28.dp, highlighted = true)
                    }
                }

                if (!isLikedSongs) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaylistActionPill(Icons.Default.Add, "Add", onAddSongs)
                        PlaylistActionPill(Icons.Default.Image, "Cover", onPickCover)
                        PlaylistActionPill(Icons.Default.Edit, "Rename", onRenamePlaylist)
                        PlaylistActionPill(Icons.Default.Delete, "Delete", onDeletePlaylist)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (songs.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (isLikedSongs) "Tap the ♥ on any song to add it here." else "No songs yet. Tap '+ Add' above.",
                        color = palette.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            items(songs, key = { it.id }) { song ->
                val active = song.id == currentId
                val isFav = song.id in favoriteIds
                LiquidGlassBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    alpha = if (active) 0.18f else 0.06f,
                    onClick = { onPlaySong(song) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.MusicNote, null, tint = if (active) palette.accent else palette.textSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, color = if (active) palette.accent else palette.textPrimary, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(formatTime(song.durationMs), color = palette.textSecondary, fontSize = 11.sp)
                        IconButton(onClick = { onToggleFavorite(song.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite", tint = if (isFav) Color(0xFFFF6B8A) else palette.textSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onOpenInfo(song) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.MoreVert, "Options", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistActionPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    LiquidGlassBox(shape = RoundedCornerShape(50), alpha = 0.10f, onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, null, tint = palette.textPrimary, modifier = Modifier.size(15.dp))
            Text(label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun BulkAddSongsDialog(
    allSongs: List<LocalSong>,
    selectedIds: List<Long>,
    onToggleSong: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add / Remove Songs") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(allSongs, key = { it.id }) { song ->
                    val checked = song.id in selectedIds
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onToggleSong(song.id) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleSong(song.id) })
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(song.artist, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

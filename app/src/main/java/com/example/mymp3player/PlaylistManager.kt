package com.example.mymp3player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val PL_PREFS = "mp3_playlists_prefs"
private const val KEY_PL = "playlists_json"
private const val KEY_LAST_ID = "last_song_id"
private const val KEY_LAST_POS = "last_song_pos"

data class UserPlaylist(
    val id: String,
    val name: String,
    val songIds: List<Long>,
    val coverPath: String? = null
)

fun saveLastPlayback(context: Context, songId: Long, positionMs: Long) {
    context.getSharedPreferences(PL_PREFS, Context.MODE_PRIVATE).edit()
        .putLong(KEY_LAST_ID, songId)
        .putLong(KEY_LAST_POS, positionMs.coerceAtLeast(0L))
        .apply()
}

fun loadLastPlayback(context: Context): Pair<Long, Long>? {
    val prefs = context.getSharedPreferences(PL_PREFS, Context.MODE_PRIVATE)
    val id = prefs.getLong(KEY_LAST_ID, -1L)
    if (id == -1L) return null
    return id to prefs.getLong(KEY_LAST_POS, 0L)
}

fun loadPlaylists(context: Context): List<UserPlaylist> {
    val raw = context.getSharedPreferences(PL_PREFS, Context.MODE_PRIVATE).getString(KEY_PL, null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            val idsArr = obj.getJSONArray("songIds")
            val ids = List(idsArr.length()) { j -> idsArr.getLong(j) }
            val cover = obj.optString("coverPath", "").ifBlank { null }
            UserPlaylist(obj.getString("id"), obj.getString("name"), ids, cover)
        }
    }.getOrDefault(emptyList())
}

fun savePlaylists(context: Context, list: List<UserPlaylist>) {
    val arr = JSONArray()
    list.forEach { pl ->
        val obj = JSONObject()
        obj.put("id", pl.id)
        obj.put("name", pl.name)
        obj.put("coverPath", pl.coverPath ?: "")
        val idsArr = JSONArray()
        pl.songIds.forEach { idsArr.put(it) }
        obj.put("songIds", idsArr)
        arr.put(obj)
    }
    context.getSharedPreferences(PL_PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PL, arr.toString()).apply()
}

fun createPlaylist(context: Context, current: List<UserPlaylist>, name: String): List<UserPlaylist> {
    val clean = name.trim()
    if (clean.isEmpty()) return current
    val updated = current + UserPlaylist(UUID.randomUUID().toString(), clean, emptyList(), null)
    savePlaylists(context, updated)
    return updated
}

fun renamePlaylist(context: Context, current: List<UserPlaylist>, playlistId: String, newName: String): List<UserPlaylist> {
    val clean = newName.trim()
    if (clean.isEmpty()) return current
    val updated = current.map { if (it.id == playlistId) it.copy(name = clean) else it }
    savePlaylists(context, updated)
    return updated
}

fun deletePlaylist(context: Context, current: List<UserPlaylist>, playlistId: String): List<UserPlaylist> {
    current.firstOrNull { it.id == playlistId }?.coverPath?.let { runCatching { File(it).delete() } }
    val updated = current.filterNot { it.id == playlistId }
    savePlaylists(context, updated)
    return updated
}

fun toggleSongInPlaylist(context: Context, current: List<UserPlaylist>, playlistId: String, songId: Long): List<UserPlaylist> {
    val updated = current.map { pl ->
        if (pl.id != playlistId) pl
        else {
            val newIds = if (songId in pl.songIds) pl.songIds - songId else pl.songIds + songId
            pl.copy(songIds = newIds)
        }
    }
    savePlaylists(context, updated)
    return updated
}

fun addSongsToPlaylist(context: Context, current: List<UserPlaylist>, playlistId: String, songIds: Set<Long>): List<UserPlaylist> {
    if (songIds.isEmpty()) return current
    val updated = current.map { pl ->
        if (pl.id != playlistId) pl
        else pl.copy(songIds = (pl.songIds + songIds).distinct())
    }
    savePlaylists(context, updated)
    return updated
}

fun removeSongsFromPlaylist(context: Context, current: List<UserPlaylist>, playlistId: String, songIds: Set<Long>): List<UserPlaylist> {
    if (songIds.isEmpty()) return current
    val updated = current.map { pl ->
        if (pl.id != playlistId) pl
        else pl.copy(songIds = pl.songIds.filterNot { it in songIds })
    }
    savePlaylists(context, updated)
    return updated
}

fun pruneDeletedFromPlaylists(context: Context, current: List<UserPlaylist>, deletedIds: Set<Long>): List<UserPlaylist> {
    if (deletedIds.isEmpty()) return current
    val updated = current.map { pl ->
        pl.copy(songIds = pl.songIds.filterNot { it in deletedIds })
    }
    savePlaylists(context, updated)
    return updated
}

fun savePlaylistCover(context: Context, current: List<UserPlaylist>, playlistId: String, uri: Uri): List<UserPlaylist> {
    val path = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bmp = BitmapFactory.decodeStream(input) ?: return@use null
            val maxDim = 600
            val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height, 1f)
            val finalBmp = if (scale < 1f) {
                Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
            } else bmp
            val outFile = File(context.filesDir, "cover_${playlistId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { out -> finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, out) }
            outFile.absolutePath
        }
    }.getOrNull() ?: return current

    current.firstOrNull { it.id == playlistId }?.coverPath?.let { runCatching { File(it).delete() } }
    val updated = current.map { if (it.id == playlistId) it.copy(coverPath = path) else it }
    savePlaylists(context, updated)
    return updated
}

fun formatTotalDuration(totalMs: Long): String {
    val totalMin = (totalMs / 60000L).coerceAtLeast(0L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return if (h > 0L) "${h}h ${m}min" else "${m}min"
}

@Composable
fun PlaylistCoverArt(
    coverPath: String?,
    isLikedSongs: Boolean = false,
    size: Dp = 56.dp,
    cornerRadius: Dp = 12.dp
) {
    val palette = LocalGlassPalette.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, coverPath) {
        value = if (coverPath != null) {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(coverPath)?.asImageBitmap() }.getOrNull()
            }
        } else null
    }

    val shape = RoundedCornerShape(cornerRadius)
    if (isLikedSongs) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xFFBE123C), Color(0xFFE11D48), Color(0xFFFF6B8A)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Favorite, null, tint = Color.White, modifier = Modifier.size(size * 0.45f))
        }
    } else if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = "Playlist Cover",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape)
        )
    } else {
        LiquidGlassBox(modifier = Modifier.size(size), shape = shape, alpha = 0.14f) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, null, tint = palette.accent, modifier = Modifier.size(size * 0.45f))
            }
        }
    }
}

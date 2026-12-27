package com.example.mymp3player

import android.content.ClipData
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SortBy(val label: String) {
    NAME("Name"),
    DURATION("Time"),
    DATE("Date"),
    SIZE("Size")
}

data class LocalSong(
    val id: Long,
    val title: String,
    val artist: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val relativePath: String,
    val uri: Uri
)

fun scanDeviceAudio(
    context: Context,
    includeAllAudio: Boolean,
    sortBy: SortBy
): List<LocalSong> {
    val list = mutableListOf<LocalSong>()
    val cols = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.SIZE,
        MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.RELATIVE_PATH
    )
    val sel = if (includeAllAudio) null else "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 5000"
    val sortSql = when (sortBy) {
        SortBy.NAME -> "${MediaStore.Audio.Media.TITLE} ASC"
        SortBy.DURATION -> "${MediaStore.Audio.Media.DURATION} DESC"
        SortBy.DATE -> "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        SortBy.SIZE -> "${MediaStore.Audio.Media.SIZE} DESC"
    }

    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        cols,
        sel,
        null,
        sortSql
    )?.use { c ->
        val idI = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val tI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val aI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val nI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
        val dI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val sI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
        val daI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
        val rpI = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
        while (c.moveToNext()) {
            val id = c.getLong(idI)
            val rawA = c.getString(aI)
            val disp = c.getString(nI) ?: "unknown"
            list.add(
                LocalSong(
                    id = id,
                    title = c.getString(tI) ?: disp.substringBeforeLast("."),
                    artist = if (rawA.isNullOrBlank() || rawA == "<unknown>") "Unknown Artist" else rawA,
                    displayName = disp,
                    durationMs = c.getLong(dI).coerceAtLeast(0L),
                    sizeBytes = c.getLong(sI).coerceAtLeast(0L),
                    dateAddedSec = c.getLong(daI).coerceAtLeast(0L),
                    relativePath = c.getString(rpI) ?: "Internal storage",
                    uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                )
            )
        }
    }
    return list
}

fun renameAudioFile(context: Context, song: LocalSong, newBaseName: String): Boolean {
    val clean = newBaseName.trim()
    if (clean.isEmpty()) return false
    val ext = song.displayName.substringAfterLast(".", "")
    val newDisplayName = if (ext.isNotEmpty()) "$clean.$ext" else clean
    val values = ContentValues().apply {
        put(MediaStore.Audio.Media.DISPLAY_NAME, newDisplayName)
        put(MediaStore.Audio.Media.TITLE, clean)
    }
    return context.contentResolver.update(song.uri, values, null, null) > 0
}

fun shareAudioFile(context: Context, song: LocalSong) {
    val mimeType = context.contentResolver.getType(song.uri) ?: "audio/*"
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, song.uri)
        putExtra(Intent.EXTRA_TITLE, song.title)
        clipData = ClipData.newRawUri(song.title, song.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(sendIntent, "Share \"${song.title}\"")
    runCatching {
        context.startActivity(chooser)
    }.onFailure {
        Toast.makeText(context, "No app found to share audio", Toast.LENGTH_SHORT).show()
    }
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60)
}

fun formatSize(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) String.format(Locale.getDefault(), "%.2f MB", mb)
    else String.format(Locale.getDefault(), "%.1f KB", kb)
}

fun formatDate(sec: Long): String {
    if (sec <= 0L) return "Unknown"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(sec * 1000L))
}

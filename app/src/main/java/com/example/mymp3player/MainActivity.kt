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

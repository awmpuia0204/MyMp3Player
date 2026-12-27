package com.example.mymp3player

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val THEME_PREFS = "mp3_theme_prefs"
private const val KEY_THEME = "app_theme_mode"

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

fun loadThemeMode(context: Context): AppThemeMode {
    val saved = context.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, "SYSTEM")
    return runCatching { AppThemeMode.valueOf(saved ?: "SYSTEM") }.getOrDefault(AppThemeMode.SYSTEM)
}

fun saveThemeMode(context: Context, mode: AppThemeMode) {
    context.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, mode.name).apply()
}

data class GlassPalette(
    val isDark: Boolean,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val sheetBg: Color,
    val glassBase: Color,
    val borderTop: Color,
    val borderBottom: Color
)

private val DarkGlassPalette = GlassPalette(
    isDark = true,
    textPrimary = Color.White,
    textSecondary = Color.White.copy(alpha = 0.65f),
    accent = Color(0xFF67E8F9),
    sheetBg = Color(0xFF0B1022),
    glassBase = Color.White,
    borderTop = Color.White.copy(alpha = 0.42f),
    borderBottom = Color.White.copy(alpha = 0.08f)
)

private val LightGlassPalette = GlassPalette(
    isDark = false,
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155).copy(alpha = 0.72f),
    accent = Color(0xFF0284C7),
    sheetBg = Color(0xFFEEF4FB),
    glassBase = Color.White,
    borderTop = Color.White.copy(alpha = 0.92f),
    borderBottom = Color(0xFF94A3B8).copy(alpha = 0.30f)
)

val LocalGlassPalette = staticCompositionLocalOf { DarkGlassPalette }

@Composable
fun LiquidGlassBackground(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (isDark) DarkGlassPalette else LightGlassPalette
    val bgBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(Color(0xFF070B19), Color(0xFF0D1B2A), Color(0xFF07131E))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xFFE0ECFF), Color(0xFFF1F5FD), Color(0xFFE2F1F8))
        )
    }

    CompositionLocalProvider(LocalGlassPalette provides palette) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush),
            content = content
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidGlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    alpha: Float = 0.10f,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = onClick != null || onLongClick != null

    val scale by animateFloatAsState(
        targetValue = if (pressed && interactive) 0.965f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "glassScale"
    )
    val flare by animateFloatAsState(
        targetValue = if (pressed && interactive) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glassFlare"
    )

    val baseAlpha = if (palette.isDark) alpha else (alpha * 2.2f + 0.32f).coerceAtMost(0.82f)
    val surfaceTop = palette.glassBase.copy(alpha = (baseAlpha + 0.14f + flare * 0.22f).coerceAtMost(0.95f))
    val surfaceBottom = palette.glassBase.copy(alpha = (baseAlpha + flare * 0.14f).coerceAtMost(0.88f))
    val rimBrush = Brush.verticalGradient(
        listOf(
            palette.borderTop.copy(alpha = (palette.borderTop.alpha + flare * 0.4f).coerceAtMost(1f)),
            palette.borderBottom.copy(alpha = (palette.borderBottom.alpha + flare * 0.25f).coerceAtMost(0.8f))
        )
    )

    val clickMod = if (interactive) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (onClick != null) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onClick()
                }
            },
            onLongClick = if (onLongClick != null) {
                {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onLongClick()
                }
            } else null
        )
    } else Modifier

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(surfaceTop, surfaceBottom)))
            .border(width = if (pressed && interactive) 1.4.dp else 1.dp, brush = rimBrush, shape = shape)
            .then(clickMod),
        content = content
    )
}

@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    highlighted: Boolean = false
) {
    val palette = LocalGlassPalette.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "btnScale"
    )
    val flare by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btnFlare"
    )

    val baseAlpha = when {
        highlighted && palette.isDark -> 0.26f
        highlighted && !palette.isDark -> 0.78f
        palette.isDark -> 0.10f
        else -> 0.52f
    }
    val fillBrush = Brush.verticalGradient(
        listOf(
            palette.glassBase.copy(alpha = (baseAlpha + 0.16f + flare * 0.30f).coerceAtMost(0.96f)),
            palette.glassBase.copy(alpha = (baseAlpha + flare * 0.20f).coerceAtMost(0.90f))
        )
    )
    val rimBrush = Brush.verticalGradient(
        listOf(
            (if (highlighted || pressed) palette.accent else palette.borderTop).copy(alpha = (0.55f + flare * 0.45f).coerceAtMost(1f)),
            palette.borderBottom
        )
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fillBrush)
            .border(width = if (pressed) 1.5.dp else 1.dp, brush = rimBrush, shape = CircleShape)
            .clickable(interactionSource = interactionSource, indication = null) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) palette.accent else palette.textPrimary,
            modifier = Modifier.size(iconSize)
        )
    }
}

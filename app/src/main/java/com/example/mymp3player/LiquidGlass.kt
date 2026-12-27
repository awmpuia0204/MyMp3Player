package com.example.mymp3player

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val THEME_PREFS = "mp3_theme_prefs"
private const val KEY_THEME = "app_theme_mode"

enum class AppThemeMode(val label: String) { SYSTEM("System"), DARK("Dark"), LIGHT("Light") }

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
    textSecondary = Color.White.copy(alpha = 0.68f),
    accent = Color(0xFF67E8F9),
    sheetBg = Color(0xFF0A0F24),
    glassBase = Color.White,
    borderTop = Color.White.copy(alpha = 0.56f),
    borderBottom = Color.White.copy(alpha = 0.14f)
)

private val LightGlassPalette = GlassPalette(
    isDark = false,
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155).copy(alpha = 0.76f),
    accent = Color(0xFF0284C7),
    sheetBg = Color(0xFFECF3FC),
    glassBase = Color.White,
    borderTop = Color.White.copy(alpha = 0.96f),
    borderBottom = Color(0xFF64748B).copy(alpha = 0.28f)
)

val LocalGlassPalette = staticCompositionLocalOf { DarkGlassPalette }

@Composable
fun AuroraCanvas(isDark: Boolean, modifier: Modifier = Modifier) {
    val baseBrush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF050814), Color(0xFF0A1026), Color(0xFF060B1A)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFEEF4FF), Color(0xFFF3F7FE), Color(0xFFE3EEFC)))
    }
    Box(modifier = modifier.fillMaxSize().background(baseBrush)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun orb(center: Offset, radius: Float, color: Color) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(color, Color.Transparent), center = center, radius = radius),
                    radius = radius,
                    center = center
                )
            }
            if (isDark) {
                orb(Offset(w * 0.15f, h * 0.14f), w * 0.85f, Color(0xFF06B6D4).copy(alpha = 0.34f))
                orb(Offset(w * 0.88f, h * 0.28f), w * 0.90f, Color(0xFF7C3AED).copy(alpha = 0.38f))
                orb(Offset(w * 0.18f, h * 0.72f), w * 0.82f, Color(0xFFEC4899).copy(alpha = 0.26f))
                orb(Offset(w * 0.84f, h * 0.86f), w * 0.88f, Color(0xFF0EA5E9).copy(alpha = 0.32f))
            } else {
                orb(Offset(w * 0.15f, h * 0.14f), w * 0.85f, Color(0xFF38BDF8).copy(alpha = 0.36f))
                orb(Offset(w * 0.88f, h * 0.28f), w * 0.90f, Color(0xFFA78BFA).copy(alpha = 0.32f))
                orb(Offset(w * 0.18f, h * 0.72f), w * 0.82f, Color(0xFFF472B6).copy(alpha = 0.22f))
                orb(Offset(w * 0.84f, h * 0.86f), w * 0.88f, Color(0xFF2DD4BF).copy(alpha = 0.28f))
            }
        }
    }
}

@Composable
fun LiquidGlassScaffold(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (isDark) DarkGlassPalette else LightGlassPalette
    val backdrop = rememberGlassBackdrop()

    CompositionLocalProvider(LocalGlassPalette provides palette, LocalGlassBackdrop provides backdrop) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
                    .drawWithContent {
                        backdrop.layer.record { this@drawWithContent.drawContent() }
                        drawLayer(backdrop.layer)
                    }
            ) {
                AuroraCanvas(isDark = isDark)
                content()
            }
            Box(modifier = Modifier.fillMaxSize(), content = overlay)
        }
    }
}

@Composable
fun LiquidGlassBackground(themeMode: AppThemeMode = AppThemeMode.DARK, content: @Composable BoxScope.() -> Unit) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (isDark) DarkGlassPalette else LightGlassPalette
    CompositionLocalProvider(LocalGlassPalette provides palette) {
        Box(modifier = Modifier.fillMaxSize()) {
            AuroraCanvas(isDark = isDark)
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidGlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    alpha: Float = 0.08f,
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
        targetValue = if (pressed && interactive) 0.968f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "glassScale"
    )
    val flare by animateFloatAsState(
        targetValue = if (pressed && interactive) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glassFlare"
    )

    val base = if (palette.isDark) alpha else (alpha * 2.1f + 0.34f).coerceAtMost(0.76f)
    val fillBrush = Brush.linearGradient(
        listOf(
            palette.glassBase.copy(alpha = (base + 0.14f + flare * 0.22f).coerceAtMost(0.92f)),
            palette.glassBase.copy(alpha = (base * 0.65f + flare * 0.12f).coerceAtMost(0.78f)),
            palette.glassBase.copy(alpha = (base + 0.06f + flare * 0.16f).coerceAtMost(0.84f))
        )
    )
    val rimBrush = Brush.linearGradient(
        listOf(
            palette.borderTop.copy(alpha = (palette.borderTop.alpha + flare * 0.38f).coerceAtMost(1f)),
            Color.White.copy(alpha = if (palette.isDark) 0.06f else 0.25f),
            palette.borderBottom.copy(alpha = (palette.borderBottom.alpha + flare * 0.28f).coerceAtMost(0.85f))
        )
    )

    val clickMod = if (interactive) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = { if (onClick != null) { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onClick() } },
            onLongClick = if (onLongClick != null) ({ view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); onLongClick() }) else null
        )
    } else Modifier

    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(fillBrush)
            .border(width = if (pressed && interactive) 1.3.dp else 0.85.dp, brush = rimBrush, shape = shape)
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
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "btnScale"
    )
    val flare by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btnFlare"
    )

    val base = when {
        highlighted && palette.isDark -> 0.26f
        highlighted -> 0.72f
        palette.isDark -> 0.12f
        else -> 0.48f
    }
    val fillBrush = Brush.linearGradient(
        listOf(
            palette.glassBase.copy(alpha = (base + 0.18f + flare * 0.28f).coerceAtMost(0.95f)),
            palette.glassBase.copy(alpha = (base * 0.7f + flare * 0.18f).coerceAtMost(0.86f))
        )
    )
    val rimBrush = Brush.linearGradient(
        listOf(
            (if (highlighted || pressed) palette.accent else palette.borderTop).copy(alpha = (0.65f + flare * 0.35f).coerceAtMost(1f)),
            palette.borderBottom
        )
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(fillBrush)
            .border(width = if (pressed) 1.4.dp else 0.9.dp, brush = rimBrush, shape = CircleShape)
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

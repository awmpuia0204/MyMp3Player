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

// Pure monochrome Dark palette — zero blue, zero purple
private val DarkGlassPalette = GlassPalette(
    isDark = true,
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB0B0B0),
    accent = Color(0xFFFFFFFF),
    sheetBg = Color(0xFF0E0E0E),
    glassBase = Color(0xFFFFFFFF),
    borderTop = Color(0xFFFFFFFF).copy(alpha = 0.62f),
    borderBottom = Color(0xFFFFFFFF).copy(alpha = 0.14f)
)

// Pure monochrome Light palette — zero blue, zero purple
private val LightGlassPalette = GlassPalette(
    isDark = false,
    textPrimary = Color(0xFF0A0A0A),
    textSecondary = Color(0xFF525252),
    accent = Color(0xFF000000),
    sheetBg = Color(0xFFF5F5F5),
    glassBase = Color(0xFFFFFFFF),
    borderTop = Color(0xFFFFFFFF).copy(alpha = 0.96f),
    borderBottom = Color(0xFF000000).copy(alpha = 0.18f)
)

val LocalGlassPalette = staticCompositionLocalOf { DarkGlassPalette }

@Composable
fun AuroraCanvas(isDark: Boolean, modifier: Modifier = Modifier) {
    val baseBrush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF0A0A0A), Color(0xFF020202)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F4F4), Color(0xFFEAEAEA)))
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
                // Soft silver-smoke studio highlights so glass refracts cleanly on black
                orb(Offset(w * 0.16f, h * 0.14f), w * 0.85f, Color(0xFFFFFFFF).copy(alpha = 0.13f))
                orb(Offset(w * 0.88f, h * 0.30f), w * 0.90f, Color(0xFFCCCCCC).copy(alpha = 0.10f))
                orb(Offset(w * 0.18f, h * 0.72f), w * 0.82f, Color(0xFFA3A3A3).copy(alpha = 0.09f))
                orb(Offset(w * 0.84f, h * 0.88f), w * 0.88f, Color(0xFFE5E5E5).copy(alpha = 0.11f))
            } else {
                // Soft neutral grey depth so glass refracts cleanly on white
                orb(Offset(w * 0.16f, h * 0.14f), w * 0.85f, Color(0xFFCFCFCF).copy(alpha = 0.42f))
                orb(Offset(w * 0.88f, h * 0.30f), w * 0.90f, Color(0xFFBFBFBF).copy(alpha = 0.34f))
                orb(Offset(w * 0.18f, h * 0.72f), w * 0.82f, Color(0xFFD6D6D6).copy(alpha = 0.40f))
                orb(Offset(w * 0.84f, h * 0.88f), w * 0.88f, Color(0xFFC2C2C2).copy(alpha = 0.36f))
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

    val base = if (palette.isDark) alpha else (alpha * 2.0f + 0.42f).coerceAtMost(0.84f)
    val fillBrush = Brush.linearGradient(
        listOf(
            palette.glassBase.copy(alpha = (base + 0.12f + flare * 0.22f).coerceAtMost(0.94f)),
            palette.glassBase.copy(alpha = (base * 0.58f + flare * 0.12f).coerceAtMost(0.80f)),
            palette.glassBase.copy(alpha = (base + 0.05f + flare * 0.16f).coerceAtMost(0.86f))
        )
    )
    val rimBrush = Brush.linearGradient(
        listOf(
            palette.borderTop.copy(alpha = (palette.borderTop.alpha + flare * 0.36f).coerceAtMost(1f)),
            palette.glassBase.copy(alpha = if (palette.isDark) 0.08f else 0.30f),
            palette.borderBottom.copy(alpha = (palette.borderBottom.alpha + flare * 0.26f).coerceAtMost(0.85f))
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
        highlighted && palette.isDark -> 0.28f
        highlighted -> 0.78f
        palette.isDark -> 0.12f
        else -> 0.50f
    }
    val fillBrush = Brush.linearGradient(
        listOf(
            palette.glassBase.copy(alpha = (base + 0.16f + flare * 0.28f).coerceAtMost(0.95f)),
            palette.glassBase.copy(alpha = (base * 0.65f + flare * 0.18f).coerceAtMost(0.86f))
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
            tint = if (highlighted) palette.accent else palette.textPrimary.copy(alpha = 0.82f),
            modifier = Modifier.size(iconSize)
        )
    }
}

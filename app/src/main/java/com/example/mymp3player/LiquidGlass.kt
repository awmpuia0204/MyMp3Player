package com.example.mymp3player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun LiquidGlassBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070913))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0x664F46E5), Color.Transparent),
                    center = Offset(180f, 220f),
                    radius = 900f
                )
            )
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0x5506B6D4), Color.Transparent),
                    center = Offset(950f, 1600f),
                    radius = 1000f
                )
            ),
        content = content
    )
}

@Composable
fun LiquidGlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    alpha: Float = 0.10f,
    content: @Composable BoxScope.() -> Unit
) {
    val glassFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = alpha + 0.08f),
            Color.White.copy(alpha = alpha * 0.6f)
        )
    )
    val rimLight = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.45f),
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.25f)
        )
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(glassFill)
            .border(1.dp, rimLight, shape),
        content = content
    )
}

@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    highlighted: Boolean = false
) {
    val fill = if (highlighted) {
        Brush.verticalGradient(listOf(Color.White.copy(0.32f), Color.White.copy(0.16f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(0.14f), Color.White.copy(0.05f)))
    }
    val rim = Brush.linearGradient(
        listOf(Color.White.copy(0.55f), Color.White.copy(0.10f), Color.White.copy(0.28f))
    )
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, rim, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) Color.White else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(iconSize)
        )
    }
}

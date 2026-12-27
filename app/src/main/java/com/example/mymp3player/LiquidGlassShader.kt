package com.example.mymp3player

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float cornerRadius;
uniform float refractionPx;
uniform float dispersionPx;
uniform float bezelPx;
uniform float4 tintColor;
uniform float specularStrength;
uniform float2 touchPos;
uniform float press;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = resolution * 0.5;
    float2 p = fragCoord - halfSize;
    float r = min(cornerRadius, min(halfSize.x, halfSize.y));

    float d = sdRoundedBox(p, halfSize, r);
    float eps = 1.5;
    float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
    float2 grad = float2(dx, dy);
    float2 normal = grad / max(length(grad), 0.0001);

    float distFromEdge = max(-d, 0.0);
    float bezel = min(min(halfSize.x, halfSize.y) * 0.72, bezelPx);
    float edgeFactor = 1.0 - smoothstep(0.0, max(bezel, 1.0), distFromEdge);
    float lensPower = edgeFactor * edgeFactor;

    float2 refractOffset = -normal * lensPower * refractionPx * (1.0 + press * 0.35);
    float2 dispOffset = -normal * lensPower * dispersionPx;
    float2 minUv = float2(1.0);
    float2 maxUv = max(resolution - float2(1.0), float2(2.0));

    half4 cR = content.eval(clamp(fragCoord + refractOffset + dispOffset, minUv, maxUv));
    half4 cG = content.eval(clamp(fragCoord + refractOffset, minUv, maxUv));
    half4 cB = content.eval(clamp(fragCoord + refractOffset - dispOffset, minUv, maxUv));

    float3 col = float3(cR.r, cG.g, cB.b);
    float luma = dot(col, float3(0.299, 0.587, 0.114));
    col = mix(float3(luma), col, 1.32);
    col = mix(col, tintColor.rgb, tintColor.a);

    float2 lightDir = normalize(float2(-0.55, -0.83));
    float ndl = max(dot(normal, lightDir), 0.0);
    float specKey = ndl * ndl * ndl * ndl;
    float ndlB = max(dot(normal, -lightDir), 0.0);
    float specBounce = ndlB * ndlB * ndlB * ndlB;

    float rimThin = 1.0 - smoothstep(0.0, 2.2, distFromEdge);
    float rimGlow = 1.0 - smoothstep(0.0, 14.0, distFromEdge);
    float sheen = rimThin * (0.45 + 0.55 * specKey + 0.35 * specBounce) + rimGlow * 0.16 * specKey;

    float td = length(fragCoord - touchPos) / max(resolution.y * 0.95, 60.0);
    float touchGlow = clamp(1.0 - td, 0.0, 1.0);
    touchGlow = touchGlow * touchGlow * press * 0.28;

    col = clamp(col + float3(sheen * specularStrength + touchGlow), float3(0.0), float3(1.0));
    return half4(col.r, col.g, col.b, 1.0);
}
"""

class GlassBackdropState(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassBackdrop(): GlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdropState(layer) }
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdropState?> { null }

@Composable
fun FloatingLiquidGlass(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    pill: Boolean = false,
    blurRadius: Dp = 16.dp,
    refraction: Dp = 20.dp,
    dispersion: Dp = 3.5.dp,
    bezel: Dp = 28.dp,
    tintAlpha: Float = 0.12f,
    elevation: Dp = 14.dp,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val backdrop = LocalGlassBackdrop.current
    val density = LocalDensity.current
    val view = LocalView.current
    val shape = if (pill) RoundedCornerShape(50) else RoundedCornerShape(cornerRadius)

    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var touchPos by remember { mutableStateOf(Offset.Zero) }
    var fingerDown by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (fingerDown && onClick != null) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "floatingScale"
    )
    val pressAmt by animateFloatAsState(
        targetValue = if (fingerDown) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "floatingPress"
    )

    val shaderObj: Any? = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(LIQUID_GLASS_AGSL) else null
    }

    val tintColor = when {
        highlighted -> palette.accent
        palette.isDark -> Color(0xFFDBEAFE)
        else -> Color.White
    }
    val effectiveTintAlpha = when {
        highlighted && palette.isDark -> (tintAlpha + 0.10f).coerceAtMost(0.45f)
        highlighted -> (tintAlpha + 0.16f).coerceAtMost(0.55f)
        palette.isDark -> tintAlpha
        else -> (tintAlpha + 0.24f).coerceAtMost(0.52f)
    }

    val rimBrush = Brush.linearGradient(
        listOf(
            if (highlighted || fingerDown) palette.accent.copy(alpha = 0.85f) else palette.borderTop,
            Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.25f),
            palette.borderBottom.copy(alpha = (palette.borderBottom.alpha + pressAmt * 0.35f).coerceAtMost(0.9f))
        )
    )

    val clickMod = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Modifier.clickable(interactionSource = interactionSource, indication = null) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }
    } else Modifier

    Box(
        modifier = modifier
            .onGloballyPositioned { posInRoot = it.positionInRoot() }
            .onSizeChanged { boxSize = it }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.45f else 0.16f),
                spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.50f else 0.18f)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touchPos = down.position
                    fingerDown = true
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.pressed }
                        if (active != null) {
                            touchPos = active.position
                        } else {
                            break
                        }
                    }
                    fingerDown = false
                }
            }
            .then(clickMod)
    ) {
        if (backdrop != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        this.shape = shape
                        val w = boxSize.width.toFloat()
                        val h = boxSize.height.toFloat()
                        if (w > 2f && h > 2f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val blurPx = with(density) { blurRadius.toPx() }.coerceAtLeast(1f)
                            val blurFx = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                            renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shaderObj != null) {
                                val rs = shaderObj as RuntimeShader
                                val cornerPx = if (pill) minOf(w, h) * 0.5f else with(density) { cornerRadius.toPx() }.coerceAtMost(minOf(w, h) * 0.5f)
                                rs.setFloatUniform("resolution", w, h)
                                rs.setFloatUniform("cornerRadius", cornerPx)
                                rs.setFloatUniform("refractionPx", with(density) { refraction.toPx() })
                                rs.setFloatUniform("dispersionPx", with(density) { dispersion.toPx() })
                                rs.setFloatUniform("bezelPx", with(density) { bezel.toPx() }.coerceAtLeast(4f))
                                rs.setFloatUniform("tintColor", tintColor.red, tintColor.green, tintColor.blue, effectiveTintAlpha)
                                rs.setFloatUniform("specularStrength", if (palette.isDark) 0.52f else 0.72f)
                                rs.setFloatUniform("touchPos", touchPos.x, touchPos.y)
                                rs.setFloatUniform("press", pressAmt)
                                val lensFx = RenderEffect.createRuntimeShaderEffect(rs, "content")
                                RenderEffect.createChainEffect(lensFx, blurFx).asComposeRenderEffect()
                            } else {
                                blurFx.asComposeRenderEffect()
                            }
                        } else {
                            renderEffect = null
                        }
                    }
                    .drawBehind {
                        val relX = posInRoot.x - backdrop.origin.x
                        val relY = posInRoot.y - backdrop.origin.y
                        translate(left = -relX, top = -relY) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    .border(width = if (fingerDown) 1.3.dp else 0.9.dp, brush = rimBrush, shape = shape)
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(tintColor.copy(alpha = effectiveTintAlpha + 0.14f))
                    .border(width = 1.dp, brush = rimBrush, shape = shape)
            )
        }

        content()
    }
}

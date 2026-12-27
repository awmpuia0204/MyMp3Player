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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float2 boxCenter;
uniform float2 boxHalfSize;
uniform float cornerRadius;
uniform float refractionPx;
uniform float bezelPx;
uniform float magnify;
uniform float4 tintColor;
uniform float isDark;
uniform float specularStrength;
uniform float2 touchPos;
uniform float press;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - boxCenter;
    float r = min(cornerRadius, min(boxHalfSize.x, boxHalfSize.y));
    float d = sdRoundedBox(p, boxHalfSize, r);

    float alpha = 1.0 - smoothstep(-0.75, 0.75, d);
    if (alpha <= 0.001) {
        return half4(0.0, 0.0, 0.0, 0.0);
    }

    float eps = 1.5;
    float dx = sdRoundedBox(p + float2(eps, 0.0), boxHalfSize, r) - sdRoundedBox(p - float2(eps, 0.0), boxHalfSize, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), boxHalfSize, r) - sdRoundedBox(p - float2(0.0, eps), boxHalfSize, r);
    float2 grad = float2(dx, dy);
    float2 normal = grad / max(length(grad), 0.0001);

    float distFromEdge = max(-d, 0.0);
    float bezel = min(min(boxHalfSize.x, boxHalfSize.y) * 0.88, max(bezelPx, 4.0));
    float t = clamp(distFromEdge / bezel, 0.0, 1.0);
    float u = 1.0 - t;

    // Snell's-law refraction through convex glass dome (IOR ~1.50)
    float tilt = u * 0.90;
    float nz = sqrt(max(1.0 - tilt * tilt, 0.02));
    float3 surfN = normalize(float3(normal.x * tilt, normal.y * tilt, nz));
    float3 refracted = refract(float3(0.0, 0.0, -1.0), surfN, 1.0 / 1.50);
    float2 snellShift = refracted.xy / max(-refracted.z, 0.25);

    // Gentle center magnification + steep edge curl
    float2 centerPull = -p * (magnify * (1.0 - t * 0.22));
    float2 sampleOffset = snellShift * refractionPx * (1.0 + press * 0.30) + centerPull;

    float2 minUv = float2(1.0, 1.0);
    float2 maxUv = max(resolution - float2(1.0, 1.0), float2(2.0, 2.0));
    float2 uv = clamp(fragCoord + sampleOffset, minUv, maxUv);

    half4 raw = content.eval(uv);
    float3 col = float3(raw.r, raw.g, raw.b);

    // Pure neutral tint & subtle inner bevel thickness
    col = mix(col, tintColor.rgb, tintColor.a);
    float innerBevel = (1.0 - smoothstep(1.5, 9.0, distFromEdge)) * smoothstep(0.0, 2.5, distFromEdge);
    float bevelShade = mix(0.09, 0.16, isDark);
    col = col * (1.0 - innerBevel * bevelShade);

    // Crisp rim outline on Light mode so glass stays legible on white
    float lightLip = (1.0 - smoothstep(0.0, 1.5, distFromEdge)) * (1.0 - isDark) * 0.12;
    col = col * (1.0 - lightLip);

    // Directional Fresnel specular + opposite-side caustic bounce
    float2 lightDir = normalize(float2(-0.55, -0.83));
    float ndl = max(dot(normal, lightDir), 0.0);
    float ndlB = max(dot(normal, -lightDir), 0.0);
    float specKey = ndl * ndl * ndl * ndl;
    float specBounce = ndlB * ndlB * ndlB;

    float rimCrisp = 1.0 - smoothstep(0.0, 1.8, distFromEdge);
    float rimGlow = 1.0 - smoothstep(0.0, 12.0, distFromEdge);
    float caustic = (1.0 - smoothstep(2.0, bezel * 0.85, distFromEdge)) * specBounce * 0.16;
    float sheen = rimCrisp * (0.42 + 0.58 * specKey + 0.30 * specBounce) + rimGlow * 0.14 * specKey + caustic;

    // Touch-tracked white specular flare
    float td = length(fragCoord - touchPos) / max(boxHalfSize.y * 1.9, 60.0);
    float touchGlow = clamp(1.0 - td, 0.0, 1.0);
    touchGlow = touchGlow * touchGlow * press * 0.24;

    col = clamp(col + float3(sheen * specularStrength + touchGlow), float3(0.0), float3(1.0));
    float3 premul = col * alpha;
    return half4(premul.r, premul.g, premul.b, alpha);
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
    blurRadius: Dp = 4.dp,
    refraction: Dp = 32.dp,
    dispersion: Dp = 0.dp,
    bezel: Dp = 26.dp,
    tintAlpha: Float = 0.08f,
    elevation: Dp = 14.dp,
    highlighted: Boolean = false,
    magnify: Float = 0.055f,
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
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shaderObj != null
    val padPx = if (useAgsl) with(density) { 18.dp.toPx() } else 0f
    val padInt = padPx.roundToInt().coerceAtLeast(0)

    // Pure monochrome tint — zero blue or purple
    val tintColor = when {
        highlighted && palette.isDark -> Color.White
        palette.isDark -> Color(0xFF141414)
        else -> Color.White
    }
    val effectiveTintAlpha = when {
        highlighted && palette.isDark -> 0.14f
        highlighted -> 0.34f
        palette.isDark -> tintAlpha.coerceAtMost(0.16f)
        else -> (tintAlpha + 0.16f).coerceAtMost(0.36f)
    }
    // Keep blur very light so underlying text stays crisp enough to visibly bend
    val effectiveBlur = (blurRadius * 0.25f).coerceIn(2.dp, 5.5.dp)

    val fallbackRim = Brush.linearGradient(
        listOf(
            if (highlighted || fingerDown) palette.accent.copy(alpha = 0.85f) else palette.borderTop,
            palette.glassBase.copy(alpha = if (palette.isDark) 0.10f else 0.30f),
            palette.borderBottom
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
                ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.55f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.60f else 0.16f)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touchPos = down.position
                    fingerDown = true
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.pressed }
                        if (active != null) touchPos = active.position else break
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
                    .layout { measurable, constraints ->
                        val targetW = constraints.maxWidth.coerceAtLeast(0)
                        val targetH = constraints.maxHeight.coerceAtLeast(0)
                        val expanded = Constraints.fixed(
                            (targetW + padInt * 2).coerceAtLeast(1),
                            (targetH + padInt * 2).coerceAtLeast(1)
                        )
                        val placeable = measurable.measure(expanded)
                        layout(targetW, targetH) {
                            placeable.place(-padInt, -padInt)
                        }
                    }
                    .graphicsLayer {
                        clip = true
                        if (!useAgsl) this.shape = shape
                        val w = boxSize.width.toFloat()
                        val h = boxSize.height.toFloat()
                        if (w > 2f && h > 2f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val blurPx = with(density) { effectiveBlur.toPx() }.coerceAtLeast(1f)
                            val blurFx = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                            renderEffect = if (useAgsl) {
                                val rs = shaderObj as RuntimeShader
                                val fullW = w + padInt * 2f
                                val fullH = h + padInt * 2f
                                val cornerPx = if (pill) minOf(w, h) * 0.5f else with(density) { cornerRadius.toPx() }.coerceAtMost(minOf(w, h) * 0.5f)
                                rs.setFloatUniform("resolution", fullW, fullH)
                                rs.setFloatUniform("boxCenter", fullW * 0.5f, fullH * 0.5f)
                                rs.setFloatUniform("boxHalfSize", w * 0.5f, h * 0.5f)
                                rs.setFloatUniform("cornerRadius", cornerPx)
                                rs.setFloatUniform("refractionPx", with(density) { refraction.toPx() })
                                rs.setFloatUniform("bezelPx", with(density) { bezel.toPx() }.coerceAtLeast(4f))
                                rs.setFloatUniform("magnify", magnify)
                                rs.setFloatUniform("tintColor", tintColor.red, tintColor.green, tintColor.blue, effectiveTintAlpha)
                                rs.setFloatUniform("isDark", if (palette.isDark) 1.0f else 0.0f)
                                rs.setFloatUniform("specularStrength", if (palette.isDark) 0.62f else 0.78f)
                                rs.setFloatUniform("touchPos", touchPos.x + padInt, touchPos.y + padInt)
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
                        val relX = (posInRoot.x - padInt) - backdrop.origin.x
                        val relY = (posInRoot.y - padInt) - backdrop.origin.y
                        translate(left = -relX, top = -relY) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    .then(
                        if (!useAgsl) Modifier.border(width = if (fingerDown) 1.3.dp else 0.9.dp, brush = fallbackRim, shape = shape)
                        else Modifier
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(tintColor.copy(alpha = effectiveTintAlpha + 0.14f))
                    .border(width = 1.dp, brush = fallbackRim, shape = shape)
            )
        }

        content()
    }
}

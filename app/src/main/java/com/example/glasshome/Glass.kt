package com.example.glasshome

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

class Backdrop(val size: Size, val phase: () -> Float)
val LocalBackdrop = staticCompositionLocalOf<Backdrop> { error("No backdrop") }

fun DrawScope.wallpaper(full: Size, phase: Float, c: ColorScheme) {
    drawRect(Color(0xFF0B0B18), size = full)
    fun blob(color: Color, x: Float, y: Float, r: Float) {
        val center = Offset(full.width * x, full.height * y)
        val radius = full.width * r
        drawCircle(
            Brush.radialGradient(
                0f to color, 0.7f to color.copy(alpha = 0.85f), 1f to Color.Transparent,
                center = center, radius = radius
            ),
            radius, center
        )
    }
    blob(c.primary, 0.15f + 0.2f * phase, 0.18f, 0.62f)
    blob(c.tertiary, 0.9f - 0.15f * phase, 0.45f + 0.1f * phase, 0.55f)
    blob(Color(0xFFFF6B9A), 0.2f, 0.82f - 0.12f * phase, 0.5f)
    blob(c.secondary, 0.8f, 0.92f, 0.45f)
}

// Rounded-rect lens: bends the backdrop near the rim, with slight colour fringing.
private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float bezel;
uniform float strength;

float sdf(float2 p) {
    float2 q = abs(p) - (size * 0.5 - radius);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

half4 main(float2 c) {
    float2 p = c - size * 0.5;
    float e = clamp(1.0 + sdf(p) / bezel, 0.0, 1.0);
    float2 g = float2(sdf(p + float2(1.0, 0.0)) - sdf(p - float2(1.0, 0.0)),
                      sdf(p + float2(0.0, 1.0)) - sdf(p - float2(0.0, 1.0)));
    float2 off = -normalize(g + float2(0.0001)) * e * e * strength;
    half4 col;
    col.r = content.eval(c + off * 1.15).r;
    col.g = content.eval(c + off).g;
    col.b = content.eval(c + off * 0.85).b;
    col.a = 1.0;
    col.rgb += half3(e * e * e * 0.18);
    return col;
}
"""

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    corner: Dp = 36.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = LocalBackdrop.current
    val colors = MaterialTheme.colorScheme
    val shader = remember { RuntimeShader(LENS) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(corner)

    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(
            Modifier
                .matchParentSize()
                .clip(shape)
                .graphicsLayer {
                    if (size.minDimension > 0f) {
                        shader.setFloatUniform("size", size.width, size.height)
                        shader.setFloatUniform("radius", minOf(corner.toPx(), size.minDimension / 2))
                        shader.setFloatUniform("bezel", 24.dp.toPx())
                        shader.setFloatUniform("strength", 28.dp.toPx())
                        val blur = RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
                        val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
                        renderEffect = RenderEffect.createChainEffect(lens, blur).asComposeRenderEffect()
                    }
                }
                .drawBehind {
                    clipRect {
                        translate(-origin.x, -origin.y) {
                            wallpaper(backdrop.size, backdrop.phase(), colors)
                        }
                    }
                }
        )
        Box(
            Modifier
                .matchParentSize()
                .clip(shape)
                .drawBehind { drawRect(Color.White.copy(alpha = 0.10f)) }
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(0.75f), Color.White.copy(0.08f),
                            Color.White.copy(0.08f), Color.White.copy(0.45f)
                        )
                    ),
                    shape
                )
        )
        content()
    }
}

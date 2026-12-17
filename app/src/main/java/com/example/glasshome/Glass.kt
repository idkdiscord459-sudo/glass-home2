package com.example.glasshome

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.*

fun hex(s: String) = Color(android.graphics.Color.parseColor(s))

fun squircle(morph: Float = 0f, lobes: Int = 8, depth: Float = 0.08f): Shape = GenericShape { size, _ ->
    for (i in 0 until 180) {
        val a = i * 2f * PI.toFloat() / 180
        val c = cos(a)
        val s = sin(a)
        val sx = sign(c) * abs(c).pow(0.5f)
        val sy = sign(s) * abs(s).pow(0.5f)
        val k = 1f - depth + depth * cos(lobes * a)
        val x = size.width / 2 * (1 + sx + (k * c - sx) * morph)
        val y = size.height / 2 * (1 + sy + (k * s - sy) * morph)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

fun clockShape(lobes: Int): Shape =
    if (lobes < 3) squircle() else squircle(1f, lobes, if (lobes < 6) 0.12f else 0.07f)

class Backdrop(val size: Size, val look: Look, val photo: ImageBitmap?, val liquid: Boolean)
val LocalClockFont = compositionLocalOf<FontFamily?> { null }
val LocalBackdrop = staticCompositionLocalOf<Backdrop> { error("No backdrop") }

fun DrawScope.wallpaper(b: Backdrop) {
    val full = b.size
    val photo = b.photo
    if (photo != null) {
        // Centre crop.
        val scale = max(full.width / photo.width, full.height / photo.height)
        val w = (photo.width * scale).roundToInt()
        val h = (photo.height * scale).roundToInt()
        drawImage(
            photo,
            dstOffset = IntOffset(((full.width - w) / 2).roundToInt(), ((full.height - h) / 2).roundToInt()),
            dstSize = IntSize(w, h)
        )
        return
    }
    drawRect(Color(0xFF0B0B18), size = full)
    fun blob(color: Color, x: Float, y: Float, r: Float) {
        val center = Offset(full.width * x, full.height * y)
        val radius = full.width * r
        drawCircle(
            Brush.radialGradient(
                0f to color, 0.7f to color.copy(alpha = 0.85f), 1f to Color.Transparent,
                center = center, radius = radius
            ), radius, center
        )
    }
    val c = b.look.colors.map { hex(it) }
    blob(c[0], 0.2f, 0.18f, 0.65f)
    blob(c[1], 0.88f, 0.48f, 0.58f)
    blob(c[2], 0.2f, 0.84f, 0.55f)
}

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
    corner: Dp = 32.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = LocalBackdrop.current
    val amount = backdrop.look.glass
    val shader = remember { RuntimeShader(LENS) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(corner)

    // Liquid glass off: a plain solid panel, with no blur or refraction.
    if (!backdrop.liquid) {
        Box(modifier) {
            Box(Modifier.matchParentSize().clip(shape).background(Color(0xE61C1C28)))
            content()
        }
        return
    }

    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(
            Modifier.matchParentSize().clip(shape)
                .graphicsLayer {
                    if (size.minDimension > 0f) {
                        shader.setFloatUniform("size", size.width, size.height)
                        shader.setFloatUniform("radius", minOf(corner.toPx(), size.minDimension / 2))
                        shader.setFloatUniform("bezel", 24.dp.toPx())
                        shader.setFloatUniform("strength", (8f + 36f * amount).dp.toPx())
                        val radius = 6f + 24f * amount
                        val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                        val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
                        renderEffect = RenderEffect.createChainEffect(lens, blur).asComposeRenderEffect()
                    }
                }
                .drawBehind { clipRect { translate(-origin.x, -origin.y) { wallpaper(backdrop) } } }
        )
        Box(
            Modifier.matchParentSize().clip(shape)
                .background(Color.Black.copy(alpha = 0.16f))
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(Color.White.copy(0.75f), Color.White.copy(0.08f),
                            Color.White.copy(0.08f), Color.White.copy(0.45f))
                    ), shape
                )
        )
        content()
    }
}

@Composable
fun Card(title: String, subtitle: String = "", onClick: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Glass(Modifier.fillMaxWidth(), corner = 28.dp) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.75f))
                }
            }
            trailing()
        }
    }
}

@Composable
fun Pill(text: String, selected: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(0.4f, 500f), label = "press")
    val background by animateColorAsState(Color.White.copy(alpha = if (selected) 0.9f else 0.2f), label = "fill")
    val ink by animateColorAsState(if (selected) Color.Black else Color.White, label = "ink")
    Text(
        text,
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(background)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        color = ink,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
fun Field(value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, single: Boolean = true) {
    BasicTextField(
        value, onChange,
        singleLine = single,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
        cursorBrush = SolidColor(Color.White),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 20.dp, vertical = 14.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(hint, color = Color.White.copy(0.6f))
            inner()
        }
    )
}

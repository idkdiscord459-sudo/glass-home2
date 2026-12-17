package com.example.glasshome

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.Shape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

// One UI squircle that can morph into an Expressive scalloped shape.
// morph = 0 is a pure squircle, morph = 1 is a pure cookie.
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

fun cookie(lobes: Int, depth: Float = 0.07f): Shape = squircle(1f, lobes, depth)

package com.codewall

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight procedural scenes 10..19.
 * No disk access, bitmap allocation, random generation or per-frame collections:
 * all scenes are rendered directly into the wallpaper Canvas.
 */
class GenerativeAsciiAndTopologyEngine {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val glyphs = " .,:;irsXA253hMHGS#9B&@"
    private val glyphChars = glyphs.toCharArray()
    private val digits = "0123456789".toCharArray()
    private val rainX = FloatArray(36) { ((it * 37 + 11) % 101) / 101f }
    private val rainPhase = FloatArray(36) { ((it * 19 + 7) % 97) / 97f }
    private val nodesX = FloatArray(24) { ((it * 43 + 17) % 101) / 101f }
    private val nodesY = FloatArray(24) { ((it * 29 + 31) % 101) / 101f }

    fun draw(scene: Int, c: Canvas, w: Float, h: Float, time: Float, color: Int, density: Float = 1f) {
        c.drawColor(0xFF050914.toInt())
        when (scene) {
            10 -> asciiRose(c, w, h, time, color, density)
            11 -> asciiLake(c, w, h, time, color, density)
            12 -> fiberArcs(c, w, h, time, color)
            13 -> starburst(c, w, h, time, color)
            14 -> skillTree(c, w, h, time, color)
            15 -> asciiTorus(c, w, h, time, color, density)
            16 -> asciiWaves(c, w, h, time, color, density)
            17 -> cyberRain(c, w, h, time, color)
            18 -> wireTerrain(c, w, h, time, color)
            19 -> neuralNest(c, w, h, time, color)
            else -> asciiRose(c, w, h, time, color, density)
        }
    }

    private fun glowAt(c: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Int) {
        // Layered translucent discs avoid allocating a new gradient shader on every frame.
        glow.shader = null
        glow.style = Paint.Style.FILL
        glow.color = color
        for (i in 5 downTo 1) {
            glow.alpha = (alpha * (1f - i / 6f) * (1f - i / 6f)).toInt().coerceIn(0, 255)
            c.drawCircle(x, y, r * i / 5f, glow)
        }
        glow.alpha = 255
    }

    private fun ascii(c: Canvas, w: Float, h: Float, t: Float, color: Int, density: Float, field: (Float, Float) -> Float) {
        val cell = (18f / density.coerceIn(.65f, 1.35f)).coerceIn(12f, 25f)
        val cols = (w / (cell * .62f)).toInt().coerceIn(12, 72)
        val rows = (h / cell).toInt().coerceIn(12, 110)
        p.typeface = android.graphics.Typeface.MONOSPACE
        p.textAlign = Paint.Align.CENTER
        p.textSize = cell
        val left = (w - cols * cell * .62f) * .5f
        val top = (h - rows * cell) * .5f
        for (y in 0 until rows) {
            val ny = (y / max(1f, rows - 1f)) * 2f - 1f
            for (x in 0 until cols) {
                val nx = (x / max(1f, cols - 1f)) * 2f - 1f
                val v = field(nx, ny).coerceIn(0f, 1f)
                if (v < .12f) continue
                val idx = (v * (glyphs.length - 1)).toInt().coerceIn(0, glyphs.lastIndex)
                p.color = color
                p.alpha = (55 + v * 200f).toInt().coerceIn(0, 255)
                c.drawText(glyphChars, idx, 1, left + x * cell * .62f, top + (y + 1) * cell, p)
            }
        }
        p.alpha = 255
    }

    private fun asciiRose(c: Canvas, w: Float, h: Float, t: Float, color: Int, density: Float) {
        val pulse = .5f + .5f * sin(t * .7f)
        glowAt(c, w * .5f, h * .49f, min(w, h) * (.25f + pulse * .12f), color, 48)
        ascii(c, w, h, t, color, density) { x, y ->
            val a = kotlin.math.atan2(y, x)
            val r = sqrt(x * x + y * y)
            val petal = abs(r - (.58f * abs(cos(5f * a + t * .12f)))) 
            val stem = abs(x - .08f * sin(y * 4f)) < .035f && y > .1f
            val leaf = abs(sqrt((x + .22f).let { it * it } + (y - .18f) * (y - .18f)) - .18f) < .045f && y > .05f
            max(if (petal < .09f) 1f - petal / .12f else 0f, if (stem || leaf) .7f else 0f)
        }
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.textSize = min(w, h) * .045f
        p.alpha = 220
        c.drawText("BLOOM", w * .5f, h * .91f, p)
        p.alpha = 255
    }

    private fun asciiLake(c: Canvas, w: Float, h: Float, t: Float, color: Int, density: Float) {
        val season = ((t / 18f).toInt() % 4)
        val seasonColor = when (season) {
            0 -> 0xFF73D7FF.toInt()
            1 -> 0xFFFFB45C.toInt()
            2 -> 0xFFFF8FC7.toInt()
            else -> 0xFFB6D7FF.toInt()
        }
        ascii(c, w, h, t, seasonColor, density) { x, y ->
            val horizon = -.12f + .04f * sin(x * 5f + t * .25f)
            val mountain = abs(y - (.42f + .18f * abs(x) + .05f * sin(x * 9f))) < .045f
            val water = y > horizon && y < .86f
            val ripple = abs(sin(x * 18f + y * 7f + t * 1.4f)) * .45f
            val tree = abs(x) > .62f && abs(x) < .92f && y < .35f && sin((y + 1f) * 28f) > .2f
            when { mountain || tree -> .9f; water -> .18f + ripple; else -> .08f }
        }
        p.color = color
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1.2f, w * .0025f)
        val rippleY = h * (.64f + .025f * sin(t * 1.5f))
        for (i in 0..5) {
            val x = w * (.22f + i * .11f)
            c.drawOval(x, rippleY + i * 5f, x + w * .13f, rippleY + 9f + i * 5f, p)
        }
        p.style = Paint.Style.FILL
    }

    private fun fiberArcs(c: Canvas, w: Float, h: Float, t: Float, color: Int) {
        val cx = w * .5f; val cy = h * .52f; val radius = min(w, h) * .38f
        glowAt(c, cx, cy, radius * .9f, color, 35)
        p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = max(1.2f, w * .0022f)
        for (i in 0 until 34) {
            val a = i * (2f * PI.toFloat() / 34f) + t * .12f
            val sx = cx + cos(a) * radius
            val sy = cy + sin(a) * radius
            val ex = cx + cos(a + 1.7f + .12f * sin(t + i)) * radius * .72f
            val ey = cy + sin(a + 1.7f + .12f * sin(t + i)) * radius * .72f
            path.reset(); path.moveTo(sx, sy)
            path.cubicTo(cx + cos(a + .8f) * radius * .3f, cy + sin(a + .8f) * radius * .3f,
                cx + cos(a + 1.1f) * radius * .9f, cy + sin(a + 1.1f) * radius * .9f, ex, ey)
            p.alpha = 55 + (100f + 90f * (.5f + .5f * sin(t * 1.6f + i))).toInt()
            c.drawPath(path, p)
        }
        p.style = Paint.Style.FILL; p.alpha = 255
        c.drawCircle(cx, cy, radius * .08f, p)
    }

    private fun starburst(c: Canvas, w: Float, h: Float, t: Float, color: Int) {
        val cx = w * .5f; val cy = h * .5f; val r = min(w, h) * .43f
        glowAt(c, cx, cy, r * .65f, color, 65)
        p.color = color; p.style = Paint.Style.STROKE
        for (i in 0 until 128) {
            val a = i * (2f * PI.toFloat() / 128f) + t * .08f
            val inner = r * (.08f + .05f * sin(t * 2f + i))
            val outer = r * (.55f + .42f * (.5f + .5f * sin(t * 1.2f + i * .37f)))
            p.alpha = (75 + 160 * (.5f + .5f * sin(t + i * .17f))).toInt()
            p.strokeWidth = if (i % 7 == 0) 2.4f else 1.1f
            c.drawLine(cx + cos(a) * inner, cy + sin(a) * inner, cx + cos(a) * outer, cy + sin(a) * outer, p)
        }
        p.style = Paint.Style.FILL; p.alpha = 255
        c.drawCircle(cx, cy, r * .035f, p)
    }

    private fun skillTree(c: Canvas, w: Float, h: Float, t: Float, color: Int) {
        val n = nodesX.size
        p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = max(1f, w * .002f)
        for (i in 0 until n) {
            val x = nodesX[i] * w; val y = nodesY[i] * h
            val parent = (i - 1) / 2
            if (i > 0) {
                val px = nodesX[parent] * w; val py = nodesY[parent] * h
                path.reset(); path.moveTo(px, py); path.quadTo((px + x) * .5f + sin(t + i) * 18f, (py + y) * .5f, x, y)
                p.alpha = 65 + (100f * (.5f + .5f * sin(t + i * .4f))).toInt()
                c.drawPath(path, p)
            }
            p.style = Paint.Style.FILL; p.alpha = 190
            c.drawCircle(x, y, (3f + 2f * (.5f + .5f * sin(t * 2f + i))) * w / 500f, p)
            p.style = Paint.Style.STROKE; p.alpha = 255
            c.drawCircle(x, y, 7f * w / 500f, p)
        }
        p.style = Paint.Style.FILL; p.alpha = 255
        p.textAlign = Paint.Align.CENTER; p.textSize = min(w, h) * .035f
        c.drawText("NEON SKILL TREE", w * .5f, h * .94f, p)
    }

    private fun asciiTorus(c: Canvas, w: Float, h: Float, t: Float, color: Int, density: Float) {
        ascii(c, w, h, t, color, density) { x, y ->
            val a = kotlin.math.atan2(y, x) + t * .32f
            val r = sqrt(x * x + y * y)
            val tube = abs(r - (.48f + .13f * cos(a * 3f + t)))
            val core = abs(r - .22f)
            max(1f - tube * 7f, if (core < .035f) .8f else 0f)
        }
    }

    private fun asciiWaves(c: Canvas, w: Float, h: Float, t: Float, color: Int, density: Float) {
        ascii(c, w, h, t, color, density) { x, y ->
            val wave = .18f * sin(x * 7f + t) + .12f * sin(x * 13f - t * .7f) + .07f * cos(x * 23f + t * .4f)
            val d = abs(y - wave)
            val bands = abs(sin((y - wave) * 23f + t))
            (1f - d * 2.6f).coerceAtLeast(0f) * (.45f + bands * .55f)
        }
    }

    private fun cyberRain(c: Canvas, w: Float, h: Float, t: Float, color: Int) {
        c.drawColor(0xFF020806.toInt())
        p.typeface = android.graphics.Typeface.MONOSPACE
        p.textAlign = Paint.Align.CENTER
        p.textSize = max(12f, w / 42f)
        val cell = p.textSize
        for (i in rainX.indices) {
            val x = rainX[i] * w
            val head = ((rainPhase[i] + t * (.12f + (i % 5) * .025f)) % 1.25f) * h
            for (j in 0 until 13) {
                val y = head - j * cell
                if (y < 0f || y > h) continue
                val ch = ((i * 13 + j * 7 + (t * 5f).toInt()) % 10)
                p.color = if (j == 0) Color.WHITE else color
                p.alpha = if (j == 0) 255 else (180 - j * 12).coerceAtLeast(20)
                c.drawText(digits, ch, 1, x, y, p)
            }
        }
        p.alpha = 255
    }

    private fun wireTerrain(c: Canvas, w: Float, h: Float, t: Float, color: Int) {
        val rows = 15; val cols = 27
        p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = max(1f, w * .0018f)
        for (r in 0 until rows) {
            path.reset()
            for (i in 0 until cols) {
                val x = (i / (cols - 1f) - .5f) * w * 1.2f
                val z = r / (rows - 1f)
                val y = h * (.38f + z * .5f) - (sin(x * .018f + t * .7f) + cos(x * .012f - t * .5f)) * h * .055f
                val px = w * .5f + x * (1f - z * .48f)
                if (i == 0) path.moveTo(px, y) else path.lineTo(px, y)
            }
            p.alpha = 65 + r * 10
            c.drawPath(path, p)
        }
        for (i in 0 until cols) {
            path.reset()
            for (r in 0 until rows) {
                val z = r / (rows - 1f)
                val x = (i / (cols - 1f) - .5f) * w * 1.2f
                val y = h * (.38f + z * .5f) - (sin(x * .018f + t * .7f) + cos(x * .012f - t * .5f)) * h * .055f
                val px = w * .5f + x * (1f - z * .48f)
                if (r == 0) path.moveTo(px, y) else path.lineTo(px, y)
            }
            p.alpha = 45
            c.drawPath(path, p)
        }
        p.style = Paint.Style.FILL; p.alpha = 255
    }

    private fun neuralNest(c: Canvas, w: Float, h: Float, t: Float, color: Int) {
        val cx = w * .5f; val cy = h * .5f; val r = min(w, h) * .34f
        glowAt(c, cx, cy, r * 1.2f, color, 42)
        p.color = color; p.style = Paint.Style.STROKE
        for (ring in 1..5) {
            val rr = r * ring / 5f
            rect.set(cx - rr, cy - rr, cx + rr, cy + rr)
            c.drawCircle(cx, cy, rr, p)
        }
        for (i in 0 until 72) {
            val a = i * (2f * PI.toFloat() / 72f) + t * (.1f + (i % 3) * .02f)
            val rr = r * (.35f + .55f * (.5f + .5f * sin(t * 1.8f + i * .7f)))
            val x = cx + cos(a) * rr
            val y = cy + sin(a) * rr
            p.alpha = 70 + (150f * (.5f + .5f * sin(t + i))).toInt()
            p.strokeWidth = if (i % 8 == 0) 2.2f else 1f
            c.drawLine(cx, cy, x, y, p)
            if (i % 3 == 0) {
                p.style = Paint.Style.FILL
                c.drawCircle(x, y, 2.5f, p)
                p.style = Paint.Style.STROKE
            }
        }
        p.alpha = 255; p.style = Paint.Style.FILL
        c.drawCircle(cx, cy, r * .045f, p)
    }
}

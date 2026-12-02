package com.codewall

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathEffect
import android.graphics.PathMeasure
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * Neon brush renderer.
 *
 * Stroke points are stored in normalized coordinates, so the same drawing scales to any
 * wallpaper resolution. Geometry and dash effects are cached until the canvas size changes.
 */
class NeonBrush {
    class Stroke(
        val color: Int,
        val width: Float,
        val pts: FloatArray,
        val coreColor: Int = color,
        val glowColor: Int = color,
        val style: Int = 0,
        val rainbow: Boolean = false,
        val lifetimeMs: Long = 0L,
        val createdAt: Long = System.currentTimeMillis(),
        val groupId: Long = 0L
    )

    private class Built(
        val path: Path,
        val measure: PathMeasure,
        val length: Float,
        val width: Float,
        val coreColor: Int,
        val glowColor: Int,
        val style: Int,
        val rainbow: Boolean,
        val lifetimeMs: Long,
        val createdAt: Long,
        val groupId: Long,
        val pathEffect: PathEffect?
    )

    val strokes = ArrayList<Stroke>()
    private var built = ArrayList<Built>()
    private var builtWidth = 0f
    private var builtHeight = 0f
    private var dirty = true

    private val position = FloatArray(2)
    private val hsv = FloatArray(3)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun load(json: String) {
        strokes.clear()
        try {
            val array = JSONArray(json)
            for (index in 0 until min(array.length(), MAX_STROKES)) {
                val item = array.getJSONObject(index)
                val points = item.getJSONArray("p")
                val pointCount = min(points.length(), MAX_POINTS * 2) / 2 * 2
                if (pointCount < 4) continue

                val color = item.getInt("c") or 0xFF000000.toInt()
                val values = FloatArray(pointCount) {
                    points.getDouble(it).toFloat().coerceIn(0f, 1f)
                }
                strokes.add(
                    Stroke(
                        color = color,
                        width = item.optDouble("w", 4.0).toFloat().coerceIn(1f, 12f),
                        pts = values,
                        coreColor = item.optInt("core", color) or 0xFF000000.toInt(),
                        glowColor = item.optInt("glow", color) or 0xFF000000.toInt(),
                        style = item.optInt("style", 0).coerceIn(0, 4),
                        rainbow = item.optBoolean("rainbow", false),
                        lifetimeMs = item.optLong("life", 0L).coerceAtLeast(0L),
                        createdAt = item.optLong("at", System.currentTimeMillis()),
                        groupId = item.optLong("group", index.toLong() + 1L)
                    )
                )
            }
        } catch (_: Exception) {
            strokes.clear()
        }
        dirty = true
    }

    fun toJson(): String {
        val array = JSONArray()
        for (stroke in strokes) {
            val item = JSONObject()
            item.put("c", stroke.color)
            item.put("w", stroke.width.toDouble())
            item.put("core", stroke.coreColor)
            item.put("glow", stroke.glowColor)
            item.put("style", stroke.style)
            item.put("rainbow", stroke.rainbow)
            item.put("life", stroke.lifetimeMs)
            item.put("at", stroke.createdAt)
            item.put("group", stroke.groupId)
            val points = JSONArray()
            for (value in stroke.pts) {
                points.put(Math.round(value * 10000f) / 10000.0)
            }
            item.put("p", points)
            array.put(item)
        }
        return array.toString()
    }

    fun add(stroke: Stroke) {
        if (strokes.size >= MAX_STROKES) return
        strokes.add(stroke)
        dirty = true
    }

    fun addGroup(group: List<Stroke>) {
        if (group.isEmpty()) return
        val available = (MAX_STROKES - strokes.size).coerceAtLeast(0)
        if (available == 0) return
        strokes.addAll(group.take(available))
        dirty = true
    }

    fun removeLast(): Stroke? {
        if (strokes.isEmpty()) return null
        dirty = true
        return strokes.removeAt(strokes.lastIndex)
    }

    fun removeLastGroup(): List<Stroke> {
        if (strokes.isEmpty()) return emptyList()
        val groupId = strokes.last().groupId
        val removed = ArrayList<Stroke>()
        if (groupId == 0L) {
            removed.add(strokes.removeAt(strokes.lastIndex))
        } else {
            while (strokes.isNotEmpty() && strokes.last().groupId == groupId) {
                removed.add(strokes.removeAt(strokes.lastIndex))
            }
            removed.reverse()
        }
        dirty = true
        return removed
    }

    fun clear() {
        strokes.clear()
        dirty = true
    }

    fun hasActiveFade(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return strokes.any { stroke ->
            stroke.lifetimeMs > 0L && nowMillis - stroke.createdAt < stroke.lifetimeMs
        }
    }

    private fun rebuild(width: Float, height: Float) {
        val next = ArrayList<Built>(strokes.size)
        val baseUnit = min(width, height) * 0.0045f
        for (stroke in strokes) {
            val path = Path()
            val count = stroke.pts.size / 2
            path.moveTo(stroke.pts[0] * width, stroke.pts[1] * height)
            if (count == 2) {
                path.lineTo(stroke.pts[2] * width, stroke.pts[3] * height)
            } else {
                for (index in 1 until count - 1) {
                    val middleX = (stroke.pts[2 * index] + stroke.pts[2 * index + 2]) * 0.5f * width
                    val middleY = (stroke.pts[2 * index + 1] + stroke.pts[2 * index + 3]) * 0.5f * height
                    path.quadTo(
                        stroke.pts[2 * index] * width,
                        stroke.pts[2 * index + 1] * height,
                        middleX,
                        middleY
                    )
                }
                path.lineTo(
                    stroke.pts[2 * count - 2] * width,
                    stroke.pts[2 * count - 1] * height
                )
            }

            val measure = PathMeasure(path, false)
            if (measure.length < 1f) continue
            val base = baseUnit * stroke.width
            val effect = when (stroke.style) {
                2 -> DashPathEffect(floatArrayOf(base * 3f, base * 2f), 0f)
                3 -> DashPathEffect(floatArrayOf(base * 1.4f, base * 0.65f, base * 0.35f, base * 1.1f), 0f)
                else -> null
            }
            next.add(
                Built(
                    path = path,
                    measure = measure,
                    length = measure.length,
                    width = stroke.width,
                    coreColor = stroke.coreColor,
                    glowColor = stroke.glowColor,
                    style = stroke.style,
                    rainbow = stroke.rainbow,
                    lifetimeMs = stroke.lifetimeMs,
                    createdAt = stroke.createdAt,
                    groupId = stroke.groupId,
                    pathEffect = effect
                )
            )
        }
        built = next
        builtWidth = width
        builtHeight = height
        dirty = false
    }

    private fun mixWithWhite(color: Int, amount: Float): Int {
        val red = (Color.red(color) + (255 - Color.red(color)) * amount).toInt()
        val green = (Color.green(color) + (255 - Color.green(color)) * amount).toInt()
        val blue = (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt()
        return Color.rgb(red, green, blue)
    }

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSeconds: Float,
        speed: Float,
        glowStrength: Float,
        particles: Boolean
    ) {
        if (strokes.isEmpty() || width <= 0f || height <= 0f) return
        if (dirty || width != builtWidth || height != builtHeight) rebuild(width, height)

        val now = System.currentTimeMillis()
        val safeGlow = glowStrength.coerceIn(0.1f, 3f)
        for ((index, stroke) in built.withIndex()) {
            val fade = if (stroke.lifetimeMs > 0L) {
                (1f - (now - stroke.createdAt).toFloat() / stroke.lifetimeMs.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }
            if (fade <= 0f) continue

            val base = min(width, height) * 0.0045f * stroke.width
            val coreColor = if (stroke.rainbow) {
                Color.colorToHSV(stroke.coreColor, hsv)
                hsv[0] = (hsv[0] + timeSeconds * 48f) % 360f
                Color.HSVToColor(hsv)
            } else {
                stroke.coreColor
            }

            glowPaint.pathEffect = stroke.pathEffect
            glowPaint.color = stroke.glowColor
            glowPaint.strokeWidth = base * 4f * safeGlow
            glowPaint.alpha = (36f * fade).toInt()
            canvas.drawPath(stroke.path, glowPaint)

            glowPaint.strokeWidth = base * 2.2f * safeGlow
            glowPaint.alpha = (82f * fade).toInt()
            canvas.drawPath(stroke.path, glowPaint)

            glowPaint.color = mixWithWhite(coreColor, 0.42f)
            glowPaint.strokeWidth = base
            glowPaint.alpha = (245f * fade).toInt()
            canvas.drawPath(stroke.path, glowPaint)

            if (stroke.style == 1) {
                canvas.save()
                canvas.translate(0f, base * 1.8f)
                glowPaint.color = stroke.glowColor
                glowPaint.strokeWidth = base * 0.8f
                glowPaint.alpha = (185f * fade).toInt()
                canvas.drawPath(stroke.path, glowPaint)
                canvas.restore()
            }
            glowPaint.pathEffect = null

            val impulseCount = if (stroke.style == 4) 5 else 3
            val impulseSpeed = speed * (0.8f + 0.15f * (index % 3))
            for (impulse in 0 until impulseCount) {
                val distance = ((timeSeconds * impulseSpeed * 0.35f + impulse / impulseCount.toFloat()) % 1f) * stroke.length
                if (!stroke.measure.getPosTan(distance, position, null)) continue

                dotPaint.color = Color.WHITE
                dotPaint.alpha = (255f * fade).toInt()
                canvas.drawCircle(position[0], position[1], base * 1.7f, dotPaint)

                if (particles || stroke.style == 4) {
                    for (trail in 1..4) {
                        val trailDistance = distance - trail * base * 3.5f
                        if (trailDistance < 0f) continue
                        if (!stroke.measure.getPosTan(trailDistance, position, null)) continue
                        dotPaint.color = stroke.glowColor
                        dotPaint.alpha = ((210 - trail * 45) * fade).toInt()
                        canvas.drawCircle(
                            position[0],
                            position[1],
                            base * (1.3f - trail * 0.2f),
                            dotPaint
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val MAX_STROKES = 60
        const val MAX_POINTS = 80
    }
}

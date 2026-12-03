package com.codewall

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

/**
 * Декодирует видео последовательно в фоне. На потоке WallpaperService остаётся только
 * отрисовка уже готового Bitmap; невидимые обои ставят временную шкалу на паузу.
 */
class AsciiVideoSource(
    private val context: Context,
    private val onFrameReady: () -> Unit
) {
    private val lock = Any()
    private val worker = Executors.newSingleThreadExecutor()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val destination = RectF()
    private var retriever: MediaMetadataRetriever? = null
    private var currentFrame: Bitmap? = null
    private var sourceName = ""
    private var durationMs = 0L
    private var active = false
    private var activeSince = 0L
    private var elapsedBeforePause = 0L
    private var lastRequestedMs = -1L
    private var loading = false
    private var generation = 0
    private var released = false

    fun setSource(name: String) {
        val token: Int
        synchronized(lock) {
            if (sourceName == name || released) return
            sourceName = name
            generation += 1
            token = generation
            durationMs = 0L
            lastRequestedMs = -1L
            elapsedBeforePause = 0L
            if (active) activeSince = SystemClock.uptimeMillis()
            currentFrame?.recycle()
            currentFrame = null
            loading = false
        }
        worker.execute {
            try {
                retriever?.release()
                retriever = null
                if (name.isNotBlank()) {
                    val file = VideoStore.file(context, name)
                    if (file.isFile && file.length() > 0L) {
                        val next = MediaMetadataRetriever()
                        next.setDataSource(file.absolutePath)
                        val duration = next.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                        val valid = synchronized(lock) { !released && generation == token && sourceName == name }
                        if (valid) {
                            retriever = next
                            synchronized(lock) { durationMs = duration }
                        } else next.release()
                    }
                }
            } catch (error: Throwable) {
                CrashLog.add(context, "Подготовка ASCII-видео", error)
            }
            onFrameReady()
        }
    }

    fun setActive(value: Boolean) {
        synchronized(lock) {
            if (released || active == value) return
            val now = SystemClock.uptimeMillis()
            if (value) activeSince = now
            else elapsedBeforePause += (now - activeSince).coerceAtLeast(0L)
            active = value
        }
    }

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        speed: Float = 1f,
        start: Float = 0f,
        end: Float = 1f,
        pingPong: Boolean = false
    ) {
        synchronized(lock) {
            if (released || !active || durationMs <= 0L) return
            val now = SystemClock.uptimeMillis()
            val elapsed = elapsedBeforePause + (now - activeSince).coerceAtLeast(0L)
            val segmentStart = (durationMs * start.coerceIn(0f, 0.95f)).toLong()
            val segmentEnd = (durationMs * end.coerceIn(0.05f, 1f)).toLong().coerceAtLeast(segmentStart + 1L).coerceAtMost(durationMs)
            val segmentDuration = (segmentEnd - segmentStart).coerceAtLeast(1L)
            val travel = (elapsed * (0.25f + speed.coerceIn(0f, 1f) * 1.75f)).toLong()
            val phase = if (pingPong) {
                val cycle = segmentDuration * 2L
                val p = travel % cycle
                if (p <= segmentDuration) p else cycle - p
            } else travel % segmentDuration
            val position = segmentStart + phase
            if (!loading && (lastRequestedMs < 0L || abs(position - lastRequestedMs) >= 90L)) {
                lastRequestedMs = position
                loading = true
                val token = generation
                worker.execute {
                    var decoded: Bitmap? = null
                    try {
                        decoded = retriever?.getFrameAtTime(position * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    } catch (error: Throwable) {
                        CrashLog.add(context, "Декодирование ASCII-видео", error)
                    }
                    synchronized(lock) {
                        if (!released && token == generation && decoded != null) {
                            val old = currentFrame
                            currentFrame = decoded
                            decoded = null
                            old?.recycle()
                        }
                        loading = false
                    }
                    decoded?.recycle()
                    onFrameReady()
                }
            }
            val bitmap = currentFrame ?: return
            val scale = max(width / bitmap.width, height / bitmap.height)
            val drawWidth = bitmap.width * scale
            val drawHeight = bitmap.height * scale
            destination.set(
                (width - drawWidth) * 0.5f,
                (height - drawHeight) * 0.5f,
                (width + drawWidth) * 0.5f,
                (height + drawHeight) * 0.5f
            )
            canvas.drawBitmap(bitmap, null, destination, paint)
        }
    }

    fun release() {
        synchronized(lock) {
            if (released) return
            released = true
            active = false
            generation += 1
            currentFrame?.recycle()
            currentFrame = null
        }
        worker.execute {
            try { retriever?.release() } catch (_: Throwable) { }
            retriever = null
            worker.shutdown()
        }
    }
}

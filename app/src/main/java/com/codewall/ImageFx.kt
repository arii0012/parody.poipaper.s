package com.codewall
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Обработка картинок для виджета «Картинка»: вписывание (Cover / Contain / Stretch), 9 стилей и маска по форме
 * любой фигуры (фото внутри сердца, звезды, капли…). Тяжёлая работа — один раз, в фоновом потоке.
 */
object ImageFx {
    val EFFECTS = listOf(
        "Без эффекта", "Neon Edges", "Duotone", "Pixel Art", "Blur", "Vignette",
        "Glitch", "VHS Horror", "Fisheye", "Deep Fried 144p", "Anime Bloom",
        "Manga Screentone", "ASCII-код", "Dither"
    )
    val FITS = listOf("Cover", "Contain", "Stretch")
    val BLENDS = listOf("Обычный", "Multiply", "Screen", "Add", "Soft Light")

    private fun r(p: Int) = (p shr 16) and 255
    private fun g(p: Int) = (p shr 8) and 255
    private fun b(p: Int) = p and 255
    private fun cl(v: Float): Int = v.toInt().coerceIn(0, 255)
    private fun pack(a: Int, rr: Int, gg: Int, bb: Int) = (a shl 24) or (rr shl 16) or (gg shl 8) or bb

    fun render(src: Bitmap, size: Int, fit: Int, effect: Int, mask: Bitmap?, c1: Int, c2: Int): Bitmap {
        return render(
            src, size, fit, effect, mask, c1, c2,
            1f, 0f, 0f, 0f, 1f, 0, c1, 0f, 0f, 0f
        )
    }

    /**
     * Render a photo through a code-shape mask. Pan is normalized to the output size;
     * zoom, rotation, opacity, blend and edge treatments are applied before returning.
     */
    fun render(
        src: Bitmap,
        size: Int,
        fit: Int,
        effect: Int,
        mask: Bitmap?,
        c1: Int,
        c2: Int,
        zoom: Float,
        panX: Float,
        panY: Float,
        rotation: Float,
        opacity: Float,
        blend: Int,
        outlineColor: Int,
        outlineWidth: Float,
        glowRadius: Float,
        shadowRadius: Float
    ): Bitmap {
        var outWidth = size
        var outHeight = size
        if (mask != null) {
            val scale = min(size.toFloat() / mask.width, size.toFloat() / mask.height)
            outWidth = max(8, (mask.width * scale).toInt())
            outHeight = max(8, (mask.height * scale).toInt())
        }

        val photo = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(photo)
        when (blend) {
            1 -> canvas.drawColor(Color.WHITE)
            2, 3 -> canvas.drawColor(Color.BLACK)
            4 -> canvas.drawColor(Color.rgb(128, 128, 128))
            else -> canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        }

        val sourceWidth = src.width.toFloat()
        val sourceHeight = src.height.toFloat()
        val scaleX: Float
        val scaleY: Float
        when (fit) {
            0 -> {
                val scale = max(outWidth / sourceWidth, outHeight / sourceHeight) * zoom.coerceIn(.5f, 4f)
                scaleX = scale
                scaleY = scale
            }
            1 -> {
                val scale = min(outWidth / sourceWidth, outHeight / sourceHeight) * zoom.coerceIn(.5f, 4f)
                scaleX = scale
                scaleY = scale
            }
            else -> {
                scaleX = outWidth / sourceWidth * zoom.coerceIn(.5f, 4f)
                scaleY = outHeight / sourceHeight * zoom.coerceIn(.5f, 4f)
            }
        }

        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY)
        matrix.postRotate(rotation.coerceIn(-180f, 180f), outWidth / 2f, outHeight / 2f)
        matrix.postTranslate(
            (outWidth - sourceWidth * scaleX) / 2f + panX.coerceIn(-1f, 1f) * outWidth,
            (outHeight - sourceHeight * scaleY) / 2f + panY.coerceIn(-1f, 1f) * outHeight
        )

        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (opacity.coerceIn(0f, 1f) * 255f).toInt()
            xfermode = when (blend) {
                1 -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                2 -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                3 -> PorterDuffXfermode(PorterDuff.Mode.ADD)
                4 -> PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                else -> null
            }
        }
        canvas.drawBitmap(src, matrix, photoPaint)
        photoPaint.xfermode = null

        val effected = applyEffect(photo, effect, c1, c2)
        if (effected !== photo && !photo.isRecycled) photo.recycle()
        if (mask == null) return effected

        val scaledMask = if (mask.width == outWidth && mask.height == outHeight) {
            mask
        } else {
            Bitmap.createScaledBitmap(mask, outWidth, outHeight, true)
        }
        val maskPixels = IntArray(outWidth * outHeight)
        scaledMask.getPixels(maskPixels, 0, outWidth, 0, 0, outWidth, outHeight)

        val maskedPhoto = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val maskedCanvas = Canvas(maskedPhoto)
        maskedCanvas.drawBitmap(effected, 0f, 0f, null)
        val destination = RectF(0f, 0f, outWidth.toFloat(), outHeight.toFloat())
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        maskedCanvas.drawBitmap(scaledMask, null, destination, maskPaint)

        val result = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val resultCanvas = Canvas(result)

        if (shadowRadius > 0f) {
            val shadowPixels = IntArray(maskPixels.size) { index ->
                Color.alpha(maskPixels[index]) shl 24
            }
            val shadowBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            shadowBitmap.setPixels(shadowPixels, 0, outWidth, 0, 0, outWidth, outHeight)
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                maskFilter = BlurMaskFilter((shadowRadius * size / 120f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
            }
            val offset = shadowRadius * size / 160f
            resultCanvas.drawBitmap(shadowBitmap, offset, offset, shadowPaint)
            shadowBitmap.recycle()
        }

        resultCanvas.drawBitmap(maskedPhoto, 0f, 0f, null)

        if (glowRadius > 0f || outlineWidth > 0f) {
            val edgePixels = IntArray(maskPixels.size)
            val outline = outlineColor or 0xFF000000.toInt()
            val thickness = outlineWidth.toInt().coerceIn(0, 12)
            for (y in 0 until outHeight) {
                for (x in 0 until outWidth) {
                    val index = y * outWidth + x
                    if (Color.alpha(maskPixels[index]) <= 8) continue
                    var edge = false
                    for (step in 1..max(1, thickness)) {
                        if (x - step < 0 || x + step >= outWidth || y - step < 0 || y + step >= outHeight ||
                            Color.alpha(maskPixels[y * outWidth + max(0, x - step)]) <= 8 ||
                            Color.alpha(maskPixels[y * outWidth + min(outWidth - 1, x + step)]) <= 8 ||
                            Color.alpha(maskPixels[max(0, y - step) * outWidth + x]) <= 8 ||
                            Color.alpha(maskPixels[min(outHeight - 1, y + step) * outWidth + x]) <= 8
                        ) {
                            edge = true
                            break
                        }
                    }
                    if (edge) edgePixels[index] = outline
                }
            }
            val edgeBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            edgeBitmap.setPixels(edgePixels, 0, outWidth, 0, 0, outWidth, outHeight)
            if (glowRadius > 0f) {
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = outline
                    maskFilter = BlurMaskFilter((glowRadius * size / 120f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                }
                resultCanvas.drawBitmap(edgeBitmap, 0f, 0f, glowPaint)
            }
            if (outlineWidth > 0f) resultCanvas.drawBitmap(edgeBitmap, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
            edgeBitmap.recycle()
        }

        maskedPhoto.recycle()
        if (scaledMask !== mask) scaledMask.recycle()
        if (!effected.isRecycled) effected.recycle()
        return result
    }

    private fun applyEffect(bmp: Bitmap, e: Int, c1: Int, c2: Int): Bitmap {
        if (e == 0) return bmp
        if (e == 9) return deepFried(bmp)
        if (e == 12) return ascii(bmp)
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val out = when (e) {
            1 -> neon(px, w, h, c1)
            2 -> duotone(px, c1, c2)
            3 -> pixel(px, w, h)
            4 -> blur(px, w, h, max(2, w / 60))
            5 -> vignette(px, w, h)
            6 -> glitch(px, w, h)
            7 -> vhs(px, w, h)
            8 -> fisheye(px, w, h)
            10 -> animeBloom(px, w, h, c1)
            11 -> manga(px, w, h)
            13 -> dither(px, w, h)
            else -> px
        }
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    private fun animeBloom(px: IntArray, w: Int, h: Int, tint: Int): IntArray {
        val out = IntArray(px.size)
        val tr = Color.red(tint).toFloat()
        val tg = Color.green(tint).toFloat()
        val tb = Color.blue(tint).toFloat()
        for (i in px.indices) {
            val p = px[i]
            val rr = r(p).toFloat()
            val gg = g(p).toFloat()
            val bb = b(p).toFloat()
            val lum = (rr * 0.299f + gg * 0.587f + bb * 0.114f) / 255f
            val bloom = ((lum - 0.52f) / 0.48f).coerceIn(0f, 1f)
            val saturation = 1.18f
            val average = (rr + gg + bb) / 3f
            val nr = (average + (rr - average) * saturation + tr * bloom * 0.22f).coerceIn(0f, 255f)
            val ng = (average + (gg - average) * saturation + tg * bloom * 0.22f).coerceIn(0f, 255f)
            val nb = (average + (bb - average) * saturation + tb * bloom * 0.22f).coerceIn(0f, 255f)
            out[i] = pack(p ushr 24, nr.toInt(), ng.toInt(), nb.toInt())
        }
        return out
    }

    private fun manga(px: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(px.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val index = y * w + x
                val p = px[index]
                val luminance = (r(p) * 299 + g(p) * 587 + b(p) * 114) / 1000
                val dotX = x % 6
                val dotY = y % 6
                val screen = if (dotX in 1..4 && dotY in 1..4) 28 else 0
                val threshold = (luminance + screen).coerceIn(0, 255)
                val value = if (threshold >= 132) 255 else 12
                out[index] = pack(p ushr 24, value, value, value)
            }
        }
        return out
    }

    private fun dither(px: IntArray, w: Int, h: Int): IntArray {
        val values = FloatArray(px.size) {
            val p = px[it]
            r(p) * 0.299f + g(p) * 0.587f + b(p) * 0.114f
        }
        val out = IntArray(px.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val index = y * w + x
                val old = values[index].coerceIn(0f, 255f)
                val next = if (old < 128f) 0f else 255f
                val error = old - next
                values[index] = next
                if (x + 1 < w) values[index + 1] += error * (7f / 16f)
                if (y + 1 < h) {
                    if (x > 0) values[index + w - 1] += error * (3f / 16f)
                    values[index + w] += error * (5f / 16f)
                    if (x + 1 < w) values[index + w + 1] += error * (1f / 16f)
                }
                val alpha = px[index] ushr 24
                val value = next.toInt()
                out[index] = pack(alpha, value, value, value)
            }
        }
        return out
    }

    private fun ascii(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.BLACK)
        val cell = max(4, width / 72)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = cell * 1.12f
            color = Color.WHITE
        }
        val ramp = " .,:;irsXA253hMHGS#9B&@"
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val sampleX = min(width - 1, x + cell / 2)
                val sampleY = min(height - 1, y + cell / 2)
                val p = pixels[sampleY * width + sampleX]
                val luminance = (r(p) * 299 + g(p) * 587 + b(p) * 114) / 1000
                val character = ramp[((255 - luminance) * (ramp.length - 1) / 255).coerceIn(0, ramp.lastIndex)]
                paint.alpha = p ushr 24
                canvas.drawText(character.toString(), x.toFloat(), y + paint.textSize, paint)
                x += cell
            }
            y += cell
        }
        return output
    }

    private fun neon(px: IntArray, w: Int, h: Int, c1: Int): IntArray {
        val lum = IntArray(w * h) { (r(px[it]) * 299 + g(px[it]) * 587 + b(px[it]) * 114) / 1000 }
        val out = IntArray(w * h)
        val cr = Color.red(c1); val cg = Color.green(c1); val cb = Color.blue(c1)
        for (y in 0 until h) for (x in 0 until w) {
            val xm = max(x - 1, 0); val xp = min(x + 1, w - 1); val ym = max(y - 1, 0); val yp = min(y + 1, h - 1)
            val gx = lum[y * w + xp] - lum[y * w + xm]
            val gy = lum[yp * w + x] - lum[ym * w + x]
            val mag = min(255, (sqrt((gx * gx + gy * gy).toFloat()) * 2.2f).toInt())
            val p0 = px[y * w + x]
            out[y * w + x] = pack(p0 ushr 24, min(255, cr * mag / 255 + r(p0) / 14), min(255, cg * mag / 255 + g(p0) / 14), min(255, cb * mag / 255 + b(p0) / 14))
        }
        return out
    }

    private fun duotone(px: IntArray, hi: Int, lo: Int): IntArray {
        val out = IntArray(px.size)
        for (i in px.indices) {
            val p0 = px[i]
            val t = ((r(p0) * 299 + g(p0) * 587 + b(p0) * 114) / 1000) / 255f
            out[i] = pack(p0 ushr 24, cl(Color.red(lo) + (Color.red(hi) - Color.red(lo)) * t),
                cl(Color.green(lo) + (Color.green(hi) - Color.green(lo)) * t), cl(Color.blue(lo) + (Color.blue(hi) - Color.blue(lo)) * t))
        }
        return out
    }

    private fun pixel(px: IntArray, w: Int, h: Int): IntArray {
        val step = max(2, w / 40)
        val out = IntArray(w * h)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p0 = px[min(h - 1, y + step / 2) * w + min(w - 1, x + step / 2)]
                val q = pack(p0 ushr 24, r(p0) / 64 * 64 + 32, g(p0) / 64 * 64 + 32, b(p0) / 64 * 64 + 32)
                for (yy in y until min(h, y + step)) for (xx in x until min(w, x + step)) out[yy * w + xx] = q
                x += step
            }
            y += step
        }
        return out
    }

    private fun blur(px: IntArray, w: Int, h: Int, rad: Int): IntArray {
        val tmp = IntArray(w * h)
        val out = IntArray(w * h)
        val cnt = 2 * rad + 1
        for (y in 0 until h) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in -rad..rad) { val p0 = px[y * w + i.coerceIn(0, w - 1)]; sa += p0 ushr 24; sr += r(p0); sg += g(p0); sb += b(p0) }
            for (x in 0 until w) {
                tmp[y * w + x] = pack(sa / cnt, sr / cnt, sg / cnt, sb / cnt)
                val add = px[y * w + min(w - 1, x + rad + 1)]; val rem = px[y * w + max(0, x - rad)]
                sa += (add ushr 24) - (rem ushr 24); sr += r(add) - r(rem); sg += g(add) - g(rem); sb += b(add) - b(rem)
            }
        }
        for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in -rad..rad) { val p0 = tmp[i.coerceIn(0, h - 1) * w + x]; sa += p0 ushr 24; sr += r(p0); sg += g(p0); sb += b(p0) }
            for (y in 0 until h) {
                out[y * w + x] = pack(sa / cnt, sr / cnt, sg / cnt, sb / cnt)
                val add = tmp[min(h - 1, y + rad + 1) * w + x]; val rem = tmp[max(0, y - rad) * w + x]
                sa += (add ushr 24) - (rem ushr 24); sr += r(add) - r(rem); sg += g(add) - g(rem); sb += b(add) - b(rem)
            }
        }
        return out
    }

    private fun vignette(px: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        val cx = (w - 1) / 2f; val cy = (h - 1) / 2f
        val maxd = sqrt(cx * cx + cy * cy)
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            val d = sqrt(dx * dx + dy * dy) / maxd
            val k = 1f - (((d - 0.45f) / 0.55f).coerceIn(0f, 1f)).let { it * sqrt(it) } * 0.85f
            val p0 = px[y * w + x]
            out[y * w + x] = pack(p0 ushr 24, cl(r(p0) * k), cl(g(p0) * k), cl(b(p0) * k))
        }
        return out
    }

    private fun glitch(px: IntArray, w: Int, h: Int): IntArray {
        val rnd = java.util.Random(7)
        val out = IntArray(w * h)
        val d = max(2, w / 60)
        var y = 0
        while (y < h) {
            val bandH = 4 + rnd.nextInt(max(5, h / 10))
            val shift = if (rnd.nextInt(100) < 35) rnd.nextInt(w / 6 + 1) - w / 12 else 0
            for (yy in y until min(h, y + bandH)) for (x in 0 until w) {
                val sx = (x - shift).coerceIn(0, w - 1)
                val pr = px[yy * w + (sx - d).coerceIn(0, w - 1)]
                val pg = px[yy * w + sx]
                val pb = px[yy * w + (sx + d).coerceIn(0, w - 1)]
                out[yy * w + x] = pack(pg ushr 24, r(pr), g(pg), b(pb))
            }
            y += bandH
        }
        return out
    }

    private fun vhs(px: IntArray, w: Int, h: Int): IntArray {
        val rnd = java.util.Random(11)
        val out = IntArray(w * h)
        val bleed = max(2, w / 100)
        for (y in 0 until h) {
            val shift = if (rnd.nextInt(100) < 3) rnd.nextInt(w / 8 + 1) - w / 16 else 0
            val dark = if (y % 3 == 0) 0.72f else 1f
            for (x in 0 until w) {
                val sx = (x - shift).coerceIn(0, w - 1)
                val pr = px[y * w + (sx - bleed).coerceIn(0, w - 1)]
                val pg = px[y * w + sx]
                val pb = px[y * w + (sx + bleed).coerceIn(0, w - 1)]
                var rr = r(pr).toFloat(); var gg = g(pg).toFloat(); var bb = b(pb).toFloat()
                val l = rr * 0.3f + gg * 0.59f + bb * 0.11f
                rr = (l + (rr - l) * 0.55f) * 1.15f; gg = (l + (gg - l) * 0.55f) * 0.85f; bb = (l + (bb - l) * 0.55f) * 0.85f
                val n = (rnd.nextInt(41) - 20).toFloat()
                out[y * w + x] = pack(pg ushr 24, cl((rr + n) * dark), cl((gg + n) * dark), cl((bb + n) * dark))
            }
        }
        return out
    }

    private fun fisheye(px: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        val cx = (w - 1) / 2f; val cy = (h - 1) / 2f
        val rmax = min(cx, cy)
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            val rr = sqrt(dx * dx + dy * dy) / rmax
            val f = if (rr < 1f) 0.25f + 0.75f * rr * rr else 1f
            val sx = (cx + dx * f).toInt().coerceIn(0, w - 1)
            val sy = (cy + dy * f).toInt().coerceIn(0, h - 1)
            out[y * w + x] = px[sy * w + sx]
        }
        return out
    }

    /** «Пережаренная» картинка: 144 пикселя, сверхнасыщенность и контраст, сильное JPEG-сжатие, увеличение без сглаживания. */
    private fun deepFried(bmp: Bitmap): Bitmap {
        val w = bmp.width; val h = bmp.height
        val k = 144f / max(w, h)
        val dw = max(8, (w * k).toInt()); val dh = max(8, (h * k).toInt())
        val small = Bitmap.createScaledBitmap(bmp, dw, dh, true).copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(dw * dh)
        small.getPixels(px, 0, dw, 0, 0, dw, dh)
        for (i in px.indices) {
            val p0 = px[i]
            val rr = r(p0).toFloat(); val gg = g(p0).toFloat(); val bb = b(p0).toFloat()
            val l = rr * 0.3f + gg * 0.59f + bb * 0.11f
            px[i] = pack(255, cl((l + (rr - l) * 2.2f - 128f) * 1.7f + 146f), cl((l + (gg - l) * 2.2f - 128f) * 1.7f + 146f), cl((l + (bb - l) * 2.2f - 128f) * 1.7f + 146f))
        }
        small.setPixels(px, 0, dw, 0, 0, dw, dh)
        val bo = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 7, bo)
        val dec = BitmapFactory.decodeByteArray(bo.toByteArray(), 0, bo.size())
        small.recycle()
        if (dec == null) return bmp
        val up = Bitmap.createScaledBitmap(dec, w, h, false)
        val a = IntArray(w * h); val u = IntArray(w * h)
        bmp.getPixels(a, 0, w, 0, 0, w, h)
        up.getPixels(u, 0, w, 0, 0, w, h)
        for (i in a.indices) a[i] = (a[i] and (0xFF shl 24)) or (u[i] and 0x00FFFFFF)
        bmp.setPixels(a, 0, w, 0, 0, w, h)
        if (up !== dec) up.recycle()
        dec.recycle()
        return bmp
    }
}

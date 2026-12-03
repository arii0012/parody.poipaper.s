package com.codewall
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import kotlin.math.min

/**
 * ASCII-режим («обои собраны из символов»): сцена рисуется в маленькую картинку, затем каждая ячейка
 * превращается в цветной символ по яркости. На Android 13+ это один проход шейдера на видеокарте,
 * на более старых системах работает упрощённая версия на Canvas.
 */
class AsciiFx(private val ctx: Context, private val prefs: Prefs) {
    companion object {
        val RAMPS = listOf(
            " .:-=+*#%@",
            " .'`^\",:;Il!i><~+_-?][}{1)(|/tfjrxnuvczXYUJCLQ0OZmwqpdbkhao*#MW&8%B@$",
            " 01",
            " ░▒▓█",
            " .,;:{}[]()<>/\\=+*#@"
        )
        val RAMP_NAMES = listOf("Классика", "Подробно", "Двоичный", "Блоки", "Код")
        val MODES = listOf("С картинки", "Терминал", "Акцент", "Радуга")
        val SHADER_NAMES = listOf("Оригинал", "Liquid Ether", "Pixel Blast", "Prismatic Burst", "Gradient Blinds", "Prism", "Plasma", "Faulty Terminal", "Light Rays", "Galaxy", "Dark Veil", "Cubes", "Dither Shader")

        private const val AGSL = """
uniform shader src;
uniform shader atlas;
uniform float2 iRes;
uniform float2 cell;
uniform float2 srcSize;
uniform float2 atlasSize;
uniform float nGlyph;
uniform float iTime;
uniform float iMode;
uniform float iEffect;
uniform float3 iTint;
uniform float iScan;
uniform float iBg;

half4 main(float2 fc) {
    float2 g = floor(fc / cell);
    float2 center = (g + 0.5) * cell;
    float2 uv = center / iRes;
    float3 s = src.eval(uv * srcSize).rgb;
    float2 q = uv - 0.5;
    float radius = length(q);
    float angle = atan(q.y, q.x);
    float waveFx = sin(uv.x * 10.0 + sin(uv.y * 8.0 + iTime) * 2.0 - iTime * 1.8);
    float3 fx = s;
    if (iEffect > 0.5 && iEffect < 1.5) {
        float liquid = 0.5 + 0.5 * sin(waveFx * 3.0 + radius * 18.0);
        fx = mix(float3(0.02,0.12,0.20), float3(0.12,0.95,0.78), liquid);
        fx = mix(fx, float3(0.50,0.18,0.95), 0.35 * (0.5 + 0.5 * sin(angle * 3.0 - iTime)));
    } else if (iEffect < 2.5 && iEffect > 1.5) {
        float2 cellId = floor(uv * float2(48.0, 30.0));
        float hash = fract(sin(dot(cellId, float2(127.1,311.7))) * 43758.5453);
        float pulse = step(0.72, hash) * (0.35 + 0.65 * (0.5 + 0.5 * sin(iTime * 2.0 + hash * 20.0)));
        fx = mix(float3(0.015,0.025,0.08), float3(0.2,0.75,1.0), pulse);
    } else if (iEffect < 3.5 && iEffect > 2.5) {
        float rays = pow(max(0.0, 0.5 + 0.5 * sin(angle * 18.0 + iTime * 1.7)), 7.0);
        float burst = exp(-radius * 3.2) * rays;
        fx = mix(float3(0.06,0.02,0.16), float3(1.0,0.72,0.95), burst);
        fx += float3(0.08,0.35,0.9) * (0.5 + 0.5 * sin(angle * 5.0 - iTime));
    } else if (iEffect < 4.5 && iEffect > 3.5) {
        float blinds = 0.5 + 0.5 * sin(uv.x * 42.0 + sin(uv.y * 5.0 + iTime) * 2.0);
        fx = mix(float3(0.015,0.035,0.09), float3(0.2,0.65,1.0), blinds);
    } else if (iEffect < 5.5 && iEffect > 4.5) {
        float prism = fract(angle / 6.28318 + radius * 0.7 + iTime * 0.025);
        fx = clamp(abs(fract(float3(prism,prism+0.6667,prism+0.3333))*6.0-3.0)-1.0,0.0,1.0);
        fx *= 0.35 + 0.65 * exp(-radius * 1.5);
    } else if (iEffect < 6.5 && iEffect > 5.5) {
        float plasma = sin(uv.x*9.0+iTime) + sin(uv.y*11.0-iTime*1.3) + sin((uv.x+uv.y)*8.0+iTime*.7);
        float v = 0.5 + 0.5 * sin(plasma);
        fx = mix(float3(0.02,0.01,0.12),float3(0.85,0.12,0.72),v);
        fx = mix(fx,float3(0.08,0.75,1.0),0.35*v);
    } else if (iEffect < 7.5 && iEffect > 6.5) {
        float row = floor(uv.y * 46.0);
        float flicker = fract(sin(row * 91.7 + floor(iTime*8.0)) * 43758.5);
        float glyphLine = step(0.58, fract(uv.x * 34.0 + flicker));
        fx = float3(0.12,1.0,0.38) * glyphLine * (0.25 + 0.75 * flicker);
    } else if (iEffect < 8.5 && iEffect > 7.5) {
        float beam = exp(-abs(uv.x - (0.5 + 0.28*sin(uv.y*4.0+iTime))) * 15.0);
        fx = float3(0.28,0.72,1.0) * beam * (0.35 + 0.65*(1.0-uv.y));
    } else if (iEffect < 9.5 && iEffect > 8.5) {
        float2 starCell = floor(uv * float2(80.0, 50.0));
        float star = step(0.992, fract(sin(dot(starCell,float2(12.9898,78.233))) * 43758.5));
        float twinkle = 0.45 + 0.55 * sin(iTime*2.0 + starCell.x + starCell.y);
        fx = float3(0.015,0.02,0.07) + float3(0.45,0.7,1.0)*star*twinkle;
        fx += float3(0.12,0.04,0.28) * exp(-abs(radius-0.28)*10.0);
    } else if (iEffect < 10.5 && iEffect > 9.5) {
        float veil = 0.5 + 0.5*sin(uv.x*5.0 + sin(uv.y*6.0-iTime)*2.0);
        fx = mix(float3(0.005,0.008,0.02),float3(0.18,0.26,0.52),veil*0.8);
    } else if (iEffect < 11.5 && iEffect > 10.5) {
        float2 grid = abs(fract(uv*float2(12.0,7.0))-0.5);
        float edge = step(0.46,max(grid.x,grid.y));
        fx = mix(float3(0.01,0.02,0.05),float3(0.2,0.9,0.85),edge);
    } else if (iEffect > 11.5) {
        float2 d = floor(uv * float2(90.0,55.0));
        float pattern = mod(d.x + d.y, 2.0) * 0.18 + 0.41;
        float threshold = step(pattern, dot(s,float3(0.299,0.587,0.114)));
        fx = mix(float3(0.008,0.012,0.025), float3(0.75,0.9,1.0), threshold);
    }
    s = mix(s, fx, step(0.5, iEffect) * 0.72);
    float lum = dot(s, float3(0.299, 0.587, 0.114));
    float wave = iScan * pow(max(0.0, sin(uv.y * 5.0 - iTime * 1.3)), 10.0) * 0.45;
    float l2 = clamp(lum * 1.1 + wave, 0.0, 0.999);
    float gi = floor(l2 * nGlyph);
    float2 lp = (fc - g * cell) / cell;
    float a = atlas.eval(float2((gi + lp.x) / nGlyph * atlasSize.x, lp.y * atlasSize.y)).a;
    float3 col;
    if (iMode < 0.5) {
        col = s * 1.25 + wave;
    } else if (iMode < 1.5) {
        col = float3(0.25, 1.0, 0.45) * (0.35 + lum * 0.9);
    } else if (iMode < 2.5) {
        col = iTint * (0.35 + lum * 0.9);
    } else {
        float hh = fract(uv.x * 0.6 + uv.y * 0.4 + iTime * 0.08);
        col = clamp(abs(fract(float3(hh, hh + 0.6667, hh + 0.3333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0) * (0.4 + lum);
    }
    float3 outc = mix(s * iBg, col, a);
    return half4(float4(outc, 1.0));
}
"""
    }

    private var off: Bitmap? = null
    private var offCanvas: Canvas? = null
    private var atlasBmp: Bitmap? = null
    private var atlasKey = ""
    private var atlasSh: BitmapShader? = null
    private var sourceBitmap: Bitmap? = null
    private var sourceSh: BitmapShader? = null
    private var ramp = RAMPS[0]
    private var rampCh: Array<String> = arrayOf(" ")
    private var shader: RuntimeShader? = null
    private var shaderFailed = false
    private val paint = Paint()
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hsv = FloatArray(3)
    private var px = IntArray(0)
    private var cols = 90
    private var rows = 100
    private var cw = 0f
    private var chh = 0f

    fun active(sceneIsAscii: Boolean): Boolean = prefs.asciiOn || sceneIsAscii

    /** Готовит маленькую картинку и возвращает холст, в который нужно нарисовать сцену в координатах экрана w×h. */
    fun begin(w: Float, h: Float): Canvas {
        val modern = Build.VERSION.SDK_INT >= 33 && !shaderFailed
        cols = (if (modern) prefs.asciiCols else min(prefs.asciiCols, 44)).coerceIn(30, 160)
        cw = w / cols
        chh = cw * 1.75f
        rows = maxOf(8, (h / chh).toInt() + 1)
        val ow = cols * 2; val oh = rows * 2
        var b = off
        if (b == null || b.width != ow || b.height != oh) {
            b?.recycle()
            b = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            off = b; offCanvas = Canvas(b); px = IntArray(ow * oh)
        }
        b.eraseColor(Color.BLACK)
        val oc = offCanvas!!
        oc.setMatrix(null)
        oc.scale(ow / w, oh / h)
        return oc
    }

    private fun atlas(): Bitmap {
        val r = RAMPS[prefs.asciiRamp.coerceIn(0, RAMPS.size - 1)]
        var a = atlasBmp
        if (a == null || atlasKey != r) {
            a?.recycle()
            val gw = 24; val gh = 42
            val bmp = Bitmap.createBitmap(gw * r.length, gh, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.WHITE; p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); p.textSize = 36f; p.textAlign = Paint.Align.CENTER
            val fm = p.fontMetrics
            val base = gh / 2f - (fm.ascent + fm.descent) / 2f
            for (i in r.indices) cv.drawText(r.substring(i, i + 1), gw * i + gw / 2f, base, p)
            atlasBmp = bmp; atlasKey = r; ramp = r
            rampCh = Array(r.length) { r.substring(it, it + 1) }
            atlasSh = null
            a = bmp
        }
        return a
    }

    /** Освобождает крупные буферы при уничтожении wallpaper engine. */
    fun release() {
        off?.recycle()
        off = null
        offCanvas = null
        atlasBmp?.recycle()
        atlasBmp = null
        atlasSh = null
        sourceBitmap = null
        sourceSh = null
        shader = null
        px = IntArray(0)
    }

    /** Выводит ASCII-картинку на экран. */
    fun finish(c: Canvas, w: Float, h: Float, t: Float) {
        val b = off ?: return
        if (Build.VERSION.SDK_INT >= 33 && !shaderFailed) {
            try { drawShader(c, w, h, t, b); return }
            catch (e: Throwable) { shaderFailed = true; CrashLog.add(ctx, "ASCII-шейдер (включён запасной режим)", e) }
        }
        drawFallback(c, w, h, t, b)
    }

    @TargetApi(33)
    private fun drawShader(c: Canvas, w: Float, h: Float, t: Float, b: Bitmap) {
        var sh = shader
        if (sh == null) { sh = RuntimeShader(AGSL); shader = sh }
        val at = atlas()
        var ash = atlasSh
        if (ash == null) {
            ash = BitmapShader(at, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            ash.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            atlasSh = ash
        }
        var ssh = sourceSh
        if (ssh == null || sourceBitmap !== b) {
            ssh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            ssh.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            sourceBitmap = b
            sourceSh = ssh
        }
        sh.setInputShader("src", ssh)
        sh.setInputShader("atlas", ash)
        sh.setFloatUniform("iRes", w, h)
        sh.setFloatUniform("cell", cw, chh)
        sh.setFloatUniform("srcSize", b.width.toFloat(), b.height.toFloat())
        sh.setFloatUniform("atlasSize", at.width.toFloat(), at.height.toFloat())
        sh.setFloatUniform("nGlyph", ramp.length.toFloat())
        sh.setFloatUniform("iTime", t)
        sh.setFloatUniform("iMode", prefs.asciiMode.toFloat())
        sh.setFloatUniform("iEffect", prefs.asciiShader.toFloat())
        val ac = prefs.colorInt
        sh.setFloatUniform("iTint", Color.red(ac) / 255f, Color.green(ac) / 255f, Color.blue(ac) / 255f)
        sh.setFloatUniform("iScan", prefs.asciiScan)
        sh.setFloatUniform("iBg", prefs.asciiBg)
        paint.shader = sh
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    /** Запасной вариант для Android ниже 13: символы рисуются по одному, ячеек меньше. */
    private fun drawFallback(c: Canvas, w: Float, h: Float, t: Float, b: Bitmap) {
        atlas()
        val ow = b.width; val oh = b.height
        b.getPixels(px, 0, ow, 0, 0, ow, oh)
        c.drawColor(Color.BLACK)
        tp.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        tp.textSize = chh * 0.95f
        tp.textAlign = Paint.Align.CENTER
        val mode = prefs.asciiMode
        val effect = prefs.asciiShader.coerceIn(0, AsciiFx.SHADER_NAMES.lastIndex)
        val ac = prefs.colorInt
        for (gy in 0 until rows) {
            val sy = min(oh - 1, ((gy + 0.5f) * chh / h * oh).toInt())
            for (gx in 0 until cols) {
                val sx = min(ow - 1, ((gx + 0.5f) * cw / w * ow).toInt())
                val p0 = px[sy * ow + sx]
                val r = (p0 shr 16) and 255; val g = (p0 shr 8) and 255; val bl = p0 and 255
                val lum = (r * 299 + g * 587 + bl * 114) / 255000f
                val gi = (lum * 1.1f * ramp.length).toInt().coerceIn(0, ramp.length - 1)
                if (gi == 0) continue
                tp.color = if (effect > 0) {
                    hsv[0] = ((effect * 31f + gx * 2.7f + gy * 1.3f + t * 18f) % 360f)
                    hsv[1] = if (effect == 7) 1f else .78f
                    hsv[2] = (.35f + lum * .65f).coerceIn(0f,1f)
                    Color.HSVToColor(hsv)
                } else when (mode) {
                    0 -> Color.rgb(min(255, r * 5 / 4), min(255, g * 5 / 4), min(255, bl * 5 / 4))
                    1 -> Color.rgb((60 * (0.35f + lum)).toInt().coerceIn(0, 255), (255 * (0.35f + lum * 0.65f)).toInt().coerceIn(0, 255), (115 * (0.35f + lum)).toInt().coerceIn(0, 255))
                    2 -> Color.rgb((Color.red(ac) * (0.35f + lum * 0.65f)).toInt(), (Color.green(ac) * (0.35f + lum * 0.65f)).toInt(), (Color.blue(ac) * (0.35f + lum * 0.65f)).toInt())
                    else -> { hsv[0] = ((gx * 3f + gy * 2f + t * 30f) % 360f); hsv[1] = 0.8f; hsv[2] = 0.4f + lum * 0.6f; Color.HSVToColor(hsv) }
                }
                c.drawText(rampCh[gi], (gx + 0.5f) * cw, (gy + 0.82f) * chh, tp)
            }
        }
    }
}

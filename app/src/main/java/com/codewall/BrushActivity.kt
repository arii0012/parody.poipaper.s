package com.codewall

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Touch canvas for neon strokes. Coordinates are normalized and remain resolution independent. */
class BrushCanvas(
    ctx: Context,
    private val renderer: Renderer,
    private val prefs: Prefs,
    val brush: NeonBrush
) : View(ctx) {
    var color: Int = prefs.brushGlowColor
    var coreColor: Int = prefs.brushCoreColor
    var glowColor: Int = prefs.brushGlowColor
    var brushWidth: Float = prefs.brushWidth
    var style: Int = prefs.brushStyle
    var rainbow: Boolean = prefs.brushRainbow
    var lifetimeMs: Long = prefs.brushLifetimeMs
    var symmetry: Int = prefs.brushSymmetry
    var onStroke: (() -> Unit)? = null
    var onLimit: (() -> Unit)? = null

    private val startedAt = SystemClock.uptimeMillis()
    private val currentPoints = ArrayList<Float>()
    private val livePath = Path()
    private val livePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        val widthPx = width.toFloat()
        val heightPx = height.toFloat()
        val time = (SystemClock.uptimeMillis() - startedAt) / 1000f

        renderer.render(canvas, widthPx, heightPx, time)
        brush.draw(canvas, widthPx, heightPx, time, prefs.brushSpeed, prefs.brushGlow, prefs.brushParticles)

        if (currentPoints.size >= 4) {
            livePath.reset()
            livePath.moveTo(currentPoints[0] * widthPx, currentPoints[1] * heightPx)
            var index = 2
            while (index + 1 < currentPoints.size) {
                livePath.lineTo(currentPoints[index] * widthPx, currentPoints[index + 1] * heightPx)
                index += 2
            }
            val base = min(widthPx, heightPx) * 0.0045f * brushWidth
            livePaint.pathEffect = null
            livePaint.color = glowColor
            livePaint.strokeWidth = base * 4f * prefs.brushGlow
            livePaint.alpha = 42
            canvas.drawPath(livePath, livePaint)
            livePaint.color = glowColor
            livePaint.strokeWidth = base * 2f * prefs.brushGlow
            livePaint.alpha = 105
            canvas.drawPath(livePath, livePaint)
            livePaint.color = if (rainbow) Color.WHITE else coreColor
            livePaint.strokeWidth = base
            livePaint.alpha = 255
            canvas.drawPath(livePath, livePaint)
        }
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount > 1) return true
        val widthPx = max(1, width)
        val heightPx = max(1, height)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                currentPoints.clear()
                addPoint(event.x / widthPx, event.y / heightPx, true)
            }
            MotionEvent.ACTION_MOVE -> {
                for (index in 0 until event.historySize) {
                    addPoint(event.getHistoricalX(index) / widthPx, event.getHistoricalY(index) / heightPx, false)
                }
                addPoint(event.x / widthPx, event.y / heightPx, false)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                addPoint(event.x / widthPx, event.y / heightPx, false)
                finishStroke()
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        invalidate()
        return true
    }

    private fun addPoint(x: Float, y: Float, force: Boolean) {
        val normalizedX = x.coerceIn(0f, 1f)
        val normalizedY = y.coerceIn(0f, 1f)
        val count = currentPoints.size
        if (!force && count >= 2 &&
            abs(currentPoints[count - 2] - normalizedX) + abs(currentPoints[count - 1] - normalizedY) < 0.004f
        ) return
        currentPoints.add(normalizedX)
        currentPoints.add(normalizedY)
    }

    private fun finishStroke() {
        if (currentPoints.size < 2) {
            currentPoints.clear()
            return
        }
        if (brush.strokes.size >= NeonBrush.MAX_STROKES) {
            currentPoints.clear()
            onLimit?.invoke()
            return
        }

        var points = currentPoints.toFloatArray()
        if (points.size == 2) {
            points = floatArrayOf(points[0], points[1], points[0] + 0.002f, points[1])
        }
        val pointCount = points.size / 2
        if (pointCount > NeonBrush.MAX_POINTS) {
            val reduced = FloatArray(NeonBrush.MAX_POINTS * 2)
            for (index in 0 until NeonBrush.MAX_POINTS) {
                val source = index * (pointCount - 1) / (NeonBrush.MAX_POINTS - 1)
                reduced[index * 2] = points[source * 2]
                reduced[index * 2 + 1] = points[source * 2 + 1]
            }
            points = reduced
        }

        val groupId = SystemClock.elapsedRealtimeNanos()
        val copies = createSymmetryCopies(points, symmetry)
        val strokes = copies.map { copy ->
            NeonBrush.Stroke(
                color = glowColor,
                width = brushWidth,
                pts = copy,
                coreColor = coreColor,
                glowColor = glowColor,
                style = style,
                rainbow = rainbow,
                lifetimeMs = lifetimeMs,
                createdAt = System.currentTimeMillis(),
                groupId = groupId
            )
        }
        if (brush.strokes.size + strokes.size > NeonBrush.MAX_STROKES) {
            currentPoints.clear()
            onLimit?.invoke()
            return
        }
        brush.addGroup(strokes)
        currentPoints.clear()
        onStroke?.invoke()
    }

    private fun createSymmetryCopies(points: FloatArray, requested: Int): List<FloatArray> {
        val count = when (requested) {
            2, 4, 8 -> requested
            else -> 1
        }
        if (count == 1) return listOf(points)
        val copies = ArrayList<FloatArray>(count)
        for (copyIndex in 0 until count) {
            val angle = (2.0 * PI * copyIndex / count).toFloat()
            val cosine = cos(angle)
            val sine = sin(angle)
            val transformed = FloatArray(points.size)
            var index = 0
            while (index + 1 < points.size) {
                val x = points[index] - 0.5f
                val y = points[index + 1] - 0.5f
                transformed[index] = (0.5f + x * cosine - y * sine).coerceIn(0f, 1f)
                transformed[index + 1] = (0.5f + x * sine + y * cosine).coerceIn(0f, 1f)
                index += 2
            }
            copies.add(transformed)
        }
        return copies
    }
}

class BrushActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private lateinit var ui: Ui
    private lateinit var canvasView: BrushCanvas
    private val redoGroups = ArrayList<List<NeonBrush.Stroke>>()

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Skin.load(prefs)
        ui = Ui(this)

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        val renderer = Renderer(this, prefs).apply { showBrush = false }
        val neonBrush = NeonBrush().apply { load(prefs.brushJson) }
        canvasView = BrushCanvas(this, renderer, prefs, neonBrush)
        canvasView.color = prefs.brushGlowColor
        canvasView.coreColor = prefs.brushCoreColor
        canvasView.glowColor = prefs.brushGlowColor
        canvasView.brushWidth = prefs.brushWidth
        canvasView.style = prefs.brushStyle
        canvasView.rainbow = prefs.brushRainbow
        canvasView.lifetimeMs = prefs.brushLifetimeMs
        canvasView.symmetry = prefs.brushSymmetry
        canvasView.onStroke = { redoGroups.clear(); saveBrush() }
        canvasView.onLimit = { ui.toast("Недостаточно места для всей симметричной группы. Удали лишние линии.") }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(canvasView, FrameLayout.LayoutParams(-1, -1))

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#CC070B09"))
            setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(10))
        }

        val settings = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val settingsScroll = ScrollView(this).apply {
            visibility = View.GONE
            isFillViewport = false
            addView(settings)
        }
        settingsScroll.layoutParams = LinearLayout.LayoutParams(-1, ui.dp(220))

        ui.slider(settings, "Толщина ядра", 1f, 10f, prefs.brushWidth, { value -> "%.1f".format(value) }) { value ->
            canvasView.brushWidth = value
            prefs.brushWidth = value
        }
        ui.slider(settings, "Радиус неонового ореола", 0.3f, 3f, prefs.brushGlow, { value -> "%.1f×".format(value) }) { value ->
            prefs.brushGlow = value
        }
        ui.slider(settings, "Скорость импульсов", 0.2f, 3f, prefs.brushSpeed) { value ->
            prefs.brushSpeed = value
        }

        addSettingTitle(settings, "ЦВЕТ ЯДРА")
        ui.swatches(settings, Prefs.PALETTE + Prefs.PALETTE2, (Prefs.PALETTE + Prefs.PALETTE2).indexOf(prefs.brushCoreColor)) { index ->
            val selected = (Prefs.PALETTE + Prefs.PALETTE2)[index]
            canvasView.coreColor = selected
            prefs.brushCoreColor = selected
        }
        addSettingTitle(settings, "ЦВЕТ ВНЕШНЕГО СВЕЧЕНИЯ")
        ui.swatches(settings, Prefs.PALETTE + Prefs.PALETTE2, (Prefs.PALETTE + Prefs.PALETTE2).indexOf(prefs.brushGlowColor)) { index ->
            val selected = (Prefs.PALETTE + Prefs.PALETTE2)[index]
            canvasView.color = selected
            canvasView.glowColor = selected
            prefs.brushGlowColor = selected
            prefs.brushColor = selected
        }

        ui.toggle(settings, "Радужный перелив", prefs.brushRainbow) { enabled ->
            canvasView.rainbow = enabled
            prefs.brushRainbow = enabled
        }
        ui.toggle(settings, "Постоянный рисунок", prefs.brushLifetimeMs == 0L) { permanent ->
            val lifetime = if (permanent) 0L else 15000L
            canvasView.lifetimeMs = lifetime
            prefs.brushLifetimeMs = lifetime
        }
        ui.slider(settings, "Время жизни следа", 1f, 120f,
            if (prefs.brushLifetimeMs == 0L) 15f else (prefs.brushLifetimeMs / 1000f).coerceIn(1f, 120f),
            { value -> value.toInt().toString() + " сек" }
        ) { value ->
            val lifetime = (value * 1000f).toLong()
            canvasView.lifetimeMs = lifetime
            prefs.brushLifetimeMs = lifetime
        }

        addSettingTitle(settings, "ТИП ШТРИХА")
        addChoiceRow(settings, listOf("Неон","Двойной","Пунктир","Молния","Искры"), prefs.brushStyle) { selected ->
            canvasView.style = selected
            prefs.brushStyle = selected
        }
        addSettingTitle(settings, "СИММЕТРИЯ / КАЛЕЙДОСКОП")
        addChoiceRow(settings, listOf("1 ось","2 оси","4 оси","8 осей"), listOf(1,2,4,8).indexOf(prefs.brushSymmetry).coerceAtLeast(0)) { selected ->
            val value = listOf(1,2,4,8)[selected]
            canvasView.symmetry = value
            prefs.brushSymmetry = value
        }
        ui.toggle(settings, "Частицы за импульсами", prefs.brushParticles) { enabled ->
            prefs.brushParticles = enabled
        }

        panel.addView(settingsScroll)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        ui.small(actions, "↶ ОТМЕНИТЬ") {
            val group = canvasView.brush.removeLastGroup()
            if (group.isNotEmpty()) {
                redoGroups.add(group)
                saveBrush()
            }
        }
        ui.small(actions, "↷ ВЕРНУТЬ") {
            if (redoGroups.isNotEmpty()) {
                canvasView.brush.addGroup(redoGroups.removeAt(redoGroups.lastIndex))
                saveBrush()
            }
        }
        ui.small(actions, "ОЧИСТИТЬ") {
            AlertDialog.Builder(this)
                .setTitle("Стереть весь рисунок?")
                .setPositiveButton("СТЕРЕТЬ") { _, _ ->
                    canvasView.brush.clear()
                    redoGroups.clear()
                    saveBrush()
                }
                .setNegativeButton("Отмена", null)
                .show()
        }
        ui.small(actions, "⚙ НАСТРОЙКИ") {
            settingsScroll.visibility = if (settingsScroll.visibility == View.GONE) View.VISIBLE else View.GONE
        }
        ui.small(actions, "ГОТОВО") { leaveBrushMode() }
        panel.addView(actions)
        root.addView(panel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        val exit = TextView(this).apply {
            text = "✓ ГОТОВО"
            textSize = 12f
            setTextColor(ui.TXT)
            gravity = Gravity.CENTER
            setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10))
            background = ui.bg(ui.PANEL, ui.LINE, 18)
            elevation = ui.dp(8).toFloat()
            setOnClickListener { leaveBrushMode() }
        }
        root.addView(
            exit,
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = ui.dp(28)
                rightMargin = ui.dp(14)
            }
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                leaveBrushMode()
            }
        })

        setContentView(root)
    }

    private fun addSettingTitle(parent: LinearLayout, text: String) {
        val title = TextView(this).apply {
            this.text = text
            setTextColor(ui.G)
            textSize = 10f
            setPadding(0, ui.dp(6), 0, ui.dp(4))
        }
        parent.addView(title)
    }

    private fun addChoiceRow(parent: LinearLayout, labels: List<String>, selectedIndex: Int, onSelected: (Int) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        labels.forEachIndexed { index, label ->
            val item = TextView(this).apply {
                text = label
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(if (index == selectedIndex) ui.ON else ui.TXT)
                background = ui.bg(if (index == selectedIndex) ui.G else ui.PANEL, ui.LINE, 12)
                setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8))
                setOnClickListener {
                    for (childIndex in 0 until row.childCount) {
                        val child = row.getChildAt(childIndex) as TextView
                        child.setTextColor(if (childIndex == index) ui.ON else ui.TXT)
                        child.background = ui.bg(if (childIndex == index) ui.G else ui.PANEL, ui.LINE, 12)
                    }
                    onSelected(index)
                }
            }
            row.addView(item, LinearLayout.LayoutParams(0, ui.dp(34), 1f).apply {
                marginEnd = ui.dp(4)
            })
        }
        parent.addView(row)
    }

    private fun saveBrush() {
        prefs.brushJson = canvasView.brush.toJson()
        prefs.brushOn = true
    }

    private fun leaveBrushMode() {
        saveBrush()
        finish()
    }

    override fun onPause() {
        saveBrush()
        super.onPause()
    }
}

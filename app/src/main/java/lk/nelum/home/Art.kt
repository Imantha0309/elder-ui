package lk.nelum.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.roundToInt

private fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, width: Float = 0f) =
    Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = color; it.style = style; it.strokeWidth = width }

/** Palapethi: the lotus petal border, drawn only in empty divider strips. */
class PalapethiView(context: Context) : View(context) {
    private val line = paint(Palette.FOREST, Paint.Style.STROKE, context.dp(2).toFloat())
    private val fill = paint(Palette.ROSE)

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val w = h * 1.3f
        var x = 0f
        while (x < width) {
            val outer = Path().apply {
                moveTo(x, 0f)
                quadTo(x, h * 0.65f, x + w / 2, h * 0.95f)
                quadTo(x + w, h * 0.65f, x + w, 0f)
            }
            val inner = Path().apply {
                moveTo(x + w * 0.3f, 0f)
                quadTo(x + w * 0.3f, h * 0.4f, x + w / 2, h * 0.58f)
                quadTo(x + w * 0.7f, h * 0.4f, x + w * 0.7f, 0f)
                close()
            }
            canvas.drawPath(outer, line)
            canvas.drawPath(inner, fill)
            x += w
        }
    }
}

/**
 * A lotus that blooms once, with a few araliya petals drifting down beside it.
 * It then stays still. In Low Motion Mode it is drawn already open.
 */
class LotusView(context: Context, private val still: Boolean) : View(context) {
    private var t = 1f
    private var animator: ValueAnimator? = null
    private val edge = paint(Palette.MAROON, Paint.Style.STROKE, context.dp(1).toFloat())
    private val petal = paint(Color.WHITE)
    private val heart = paint(Palette.GOLD)

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun bloom() {
        animator?.cancel()
        if (still) { t = 1f; invalidate(); return }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1600
            interpolator = DecelerateInterpolator()
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val unit = minOf(height / 64f, width / 130f)
        if (!still && t < 1f) drawAraliya(canvas, unit)
        canvas.save()
        canvas.translate(width / 2f - 60 * unit, (height - 64 * unit) / 2f)
        canvas.scale(unit, unit)
        edge.strokeWidth = 1.2f
        val open = minOf(1f, t * 1.4f)
        val colours = if (Palette.isDark) intArrayOf(Palette.FOREST, Palette.FOREST, Palette.FOREST)
        else intArrayOf(Palette.ROSE, Color.parseColor("#C78E9C"), Color.parseColor("#E2B9C1"))
        val angles = floatArrayOf(72f, 40f, 0f)
        for (layer in 0..2) {
            petal.color = colours[layer]
            val sides = if (angles[layer] == 0f) floatArrayOf(0f) else floatArrayOf(-angles[layer], angles[layer])
            for (a in sides) {
                canvas.save()
                canvas.rotate(a * open, 60f, 58f)
                val path = Path().apply {
                    moveTo(60f, 58f)
                    cubicTo(44f, 42f, 46f, 20f, 60f, 6f)
                    cubicTo(74f, 20f, 76f, 42f, 60f, 58f)
                }
                canvas.drawPath(path, petal)
                canvas.drawPath(path, edge)
                canvas.restore()
            }
        }
        canvas.restore()
    }

    private fun drawAraliya(canvas: Canvas, unit: Float) {
        val alpha = ((1f - t) * 255).toInt()
        floatArrayOf(0.08f, 0.22f, 0.78f, 0.92f).forEachIndexed { i, x ->
            canvas.save()
            canvas.translate(width * x, height * t * (0.6f + i % 2 * 0.3f))
            canvas.rotate(t * 160f)
            val white = paint(Color.WHITE).apply { this.alpha = alpha }
            val rim = paint(Palette.GOLD, Paint.Style.STROKE, unit).apply { this.alpha = alpha }
            val gold = paint(heart.color).apply { this.alpha = alpha }
            repeat(5) {
                val oval = RectF(-3f * unit, -9f * unit, 3f * unit, 0f)
                canvas.drawOval(oval, white)
                canvas.drawOval(oval, rim)
                canvas.rotate(72f)
            }
            canvas.drawCircle(0f, 0f, 2f * unit, gold)
            canvas.restore()
        }
    }
}

/**
 * The charging lotus. It fills from the bottom up to the battery percentage.
 * The movement is slow and calm; in Low Motion Mode it is completely still.
 */
class ChargingView(context: Context, private val still: Boolean = false) : View(context) {
    private var level = 0
    private var shown = 0f
    private var glow = 1f
    private var fillAnim: ValueAnimator? = null
    private var glowAnim: ValueAnimator? = null
    private val edge = paint(Palette.MAROON, Paint.Style.STROKE, 1.6f)
    private val line = paint(Palette.FOREST, Paint.Style.STROKE, 1.4f)
    private val heart = paint(Palette.GOLD)
    private val label = paint(Palette.INK).apply {
        textAlign = Paint.Align.CENTER
        typeface = Fonts.abhaya(context)
    }
    private val colours: IntArray = if (Palette.isDark)
        intArrayOf(Palette.FOREST, Palette.FOREST, Palette.FOREST)
    else intArrayOf(Palette.ROSE, Color.parseColor("#C78E9C"), Color.parseColor("#E2B9C1"))

    var showLabel = false

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun setLevel(value: Int) {
        val target = value.coerceIn(0, 100)
        if (still) {
            level = target; shown = target.toFloat(); invalidate(); return
        }
        if (level == target && fillAnim != null) return
        level = target
        fillAnim?.cancel()
        fillAnim = ValueAnimator.ofFloat(shown, target.toFloat()).apply {
            duration = 1200
            interpolator = DecelerateInterpolator()
            addUpdateListener { shown = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!still) {
            glowAnim?.cancel()
            glowAnim = ValueAnimator.ofFloat(0.5f, 1f).apply {
                duration = 2200
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener { glow = it.animatedValue as Float; invalidate() }
                start()
            }
        } else glow = 1f
    }

    override fun onDetachedFromWindow() {
        fillAnim?.cancel(); glowAnim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val labelH = if (showLabel) h * 0.18f else 0f
        val areaH = h - labelH
        val unit = minOf(w / 130f, areaH / 96f)
        canvas.save()
        canvas.translate(w / 2f - 60f * unit, (areaH - 64f * unit) / 2f)
        canvas.scale(unit, unit)

        val angles = floatArrayOf(72f, 40f, 0f)
        fun petals(clipTop: Float?, fillMode: Boolean) {
            canvas.save()
            if (clipTop != null) canvas.clipRect(0f, clipTop, 120f, 72f)
            val fillPaint = paint(0)
            for (layer in 0..2) {
                fillPaint.color = colours[layer]
                val sides = if (angles[layer] == 0f) floatArrayOf(0f) else floatArrayOf(-angles[layer], angles[layer])
                for (a in sides) {
                    canvas.save()
                    canvas.rotate(a, 60f, 58f)
                    val path = Path().apply {
                        moveTo(60f, 58f)
                        cubicTo(44f, 42f, 46f, 20f, 60f, 6f)
                        cubicTo(74f, 20f, 76f, 42f, 60f, 58f)
                    }
                    if (fillMode) canvas.drawPath(path, fillPaint)
                    canvas.drawPath(path, edge)
                    canvas.restore()
                }
            }
            canvas.restore()
        }

        // Unfilled lotus, then the filled part from the bottom up to the battery level.
        edge.alpha = (150 + 105 * glow).toInt().coerceAtMost(255)
        petals(null, false)
        val fillTop = 64f * (1f - shown / 100f)
        if (shown > 0f) {
            petals(fillTop, true)
            line.alpha = 210
            canvas.drawLine(6f, fillTop, 114f, fillTop, line)
        }
        // Heart of the lotus.
        heart.alpha = (120 + 135 * glow).toInt().coerceAtMost(255)
        canvas.drawCircle(60f, 58f, 5f, heart)
        canvas.restore()

        if (showLabel) {
            label.textSize = labelH * 0.62f
            canvas.drawText("$level%", w / 2f, h - labelH * 0.22f, label)
        }
    }
}

/** Calm square glow around the Answer button. Never flashes: one slow breath every 2.4 seconds. */
class PulseFrame(context: Context, still: Boolean) : android.widget.FrameLayout(context) {
    private var t = 0.5f
    private val line = paint(Palette.GOLD, Paint.Style.STROKE, context.dp(5).toFloat())
    private val animator = if (still) null else ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1200
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    init {
        setWillNotDraw(false)
        val pad = context.dp(12)
        setPadding(pad, pad, pad, pad)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); animator?.start() }
    override fun onDetachedFromWindow() { animator?.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val inset = context.dp(3) + (1f - t) * context.dp(6)
        line.alpha = (90 + 165 * t).toInt()
        canvas.drawRect(inset, inset, width - inset, height - inset, line)
    }
}

/** Sharp volume slider: rectangle track and square knob. Controls the ring volume. */
class VolumeBar(context: Context) : View(context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var max = 1
    private var value = 0
    private val track = paint(Palette.INK, Paint.Style.STROKE, context.dp(2).toFloat())
    private val fill = paint(Palette.FOREST)
    private val knob = paint(Palette.INK)

    init {
        minimumHeight = context.dp(44)
        minimumWidth = context.dp(90)
        isClickable = true
        contentDescription = context.getString(R.string.volume)
        refresh()
    }

    fun refresh() {
        max = audio.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
        value = audio.getStreamVolume(AudioManager.STREAM_RING).coerceIn(0, max)
        invalidate()
    }

    fun step(delta: Int) = setVolume(value + delta)

    fun setVolume(v: Int) {
        value = v.coerceIn(0, max)
        try { audio.setStreamVolume(AudioManager.STREAM_RING, value, 0) } catch (e: SecurityException) { }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val pad = context.dp(10).toFloat()
        val cy = height / 2f
        val half = context.dp(7).toFloat()
        val usable = (width - 2 * pad).coerceAtLeast(1f)
        val x = pad + usable * value / max
        canvas.drawRect(pad, cy - half, width - pad, cy + half, track)
        canvas.drawRect(pad, cy - half + context.dp(2), x, cy + half - context.dp(2), fill)
        val k = context.dp(11).toFloat()
        canvas.drawRect(x - k, cy - k, x + k, cy + k, knob)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                fromX(event.x)
                return true
            }
            MotionEvent.ACTION_UP -> {
                fromX(event.x)
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun fromX(x: Float) {
        val pad = context.dp(10).toFloat()
        val usable = (width - 2 * pad).coerceAtLeast(1f)
        val v = ((x - pad) / usable * max).roundToInt().coerceIn(0, max)
        if (v != value) setVolume(v)
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}

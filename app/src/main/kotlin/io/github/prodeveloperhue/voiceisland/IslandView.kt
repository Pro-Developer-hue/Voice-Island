package io.github.prodeveloperhue.voiceisland

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** The pill. Idle is static, so it costs no battery. */
class IslandView(
    context: Context,
    private val statusBar: Int,
    private val notch: Int
) : View(context) {
    enum class State(val width: Float, val height: Float, val label: String) {
        IDLE(36f, 0f, ""),
        LOADING(180f, 44f, "Loading"),
        LISTENING(200f, 48f, "Listening"),
        THINKING(180f, 44f, "Thinking"),
        DONE(140f, 40f, "Done"),
        MESSAGE(220f, 44f, ""),
        CONFIRM(220f, 48f, "")
    }

    var state = State.IDLE
        private set
    private var label = ""

    private val dp = resources.displayMetrics.density
    private val accent = context.getColor(R.color.accent)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var w = State.IDLE.width * dp
    private var h = heightFor(State.IDLE)
    private var phase = 0f
    private var morph: ValueAnimator? = null
    private val wave = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        duration = 900
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }

    init { contentDescription = "Voice Island" }

    /** Idle stays inside the status bar; a notch pushes everything below itself. */
    private fun heightFor(s: State) = when {
        s != State.IDLE -> notch + s.height * dp
        notch > 0 -> notch + 12 * dp
        else -> statusBar.toFloat()
    }

    fun show(next: State, text: String = next.label) {
        state = next
        label = text
        contentDescription = "Voice Island $text"
        morph?.cancel()
        val fromW = w
        val fromH = h
        morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener {
                val t = it.animatedValue as Float
                w = fromW + (next.width * dp - fromW) * t
                h = fromH + (heightFor(next) - fromH) * t
                requestLayout()
                invalidate()
            }
            start()
        }
        if (next == State.LOADING || next == State.LISTENING || next == State.THINKING) {
            if (!wave.isStarted) wave.start()
        } else wave.cancel()
    }

    fun stop() {
        morph?.cancel()
        wave.cancel()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) =
        setMeasuredDimension(w.roundToInt(), h.roundToInt())

    override fun onDraw(canvas: Canvas) {
        val edge = 1.5f * dp
        val cw = width.toFloat()
        if (state == State.IDLE) {
            val y = if (notch > 0) notch + 6 * dp else height / 2f
            paint.style = Paint.Style.FILL
            paint.color = context.getColor(R.color.bg)
            canvas.drawRoundRect(cw / 2 - 12 * dp, y - 5 * dp, cw / 2 + 12 * dp, y + 5 * dp,
                5 * dp, 5 * dp, paint)
            paint.color = accent
            canvas.drawRoundRect(cw / 2 - 7 * dp, y - 1.5f * dp, cw / 2 + 7 * dp, y + 1.5f * dp,
                1.5f * dp, 1.5f * dp, paint)
            return
        }
        val top = notch + edge
        val bottom = height - edge
        val mid = (top + bottom) / 2
        val r = (bottom - top) / 2
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.bg)
        canvas.drawRoundRect(edge, top, cw - edge, bottom, r, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = edge
        paint.color = accent
        canvas.drawRoundRect(edge, top, cw - edge, bottom, r, r, paint)
        paint.style = Paint.Style.FILL
        for (i in 0 until 5) {
            val x = 18 * dp + i * 7 * dp
            val half = when (state) {
                State.LISTENING -> 3 * dp + 8 * dp * abs(sin(phase + i * 0.9f))
                State.LOADING, State.THINKING -> 2 * dp + 3 * dp * (1 + sin(phase - i * 1.2f))
                else -> 3 * dp
            }
            canvas.drawRoundRect(x, mid - half, x + 4 * dp, mid + half, 2 * dp, 2 * dp, paint)
        }
        paint.color = 0xFFE8ECF2.toInt()
        paint.textSize = 13 * dp
        canvas.drawText(label, 62 * dp, mid + 4.5f * dp, paint)
    }
}

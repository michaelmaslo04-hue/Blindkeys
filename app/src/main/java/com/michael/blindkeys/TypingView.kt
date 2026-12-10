package com.michael.blindkeys

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * The typing surface. Top 80% is the (invisible) letter area, bottom 20% is a strip of
 * three zones: next keyboard | space | enter.
 *
 * Works with TalkBack on or off:
 *  - TalkBack off: normal touch events.
 *  - TalkBack on: explore-by-touch turns touches into hover events, so we read those.
 *    Lifting the finger (HOVER_EXIT) counts as the tap, like TalkBack's "lift to type".
 *    Fast flicks may be grabbed by TalkBack as its own gestures, so swipe slowly
 *    (a slow drag is still explore-by-touch, which we see).
 */
class TypingView(context: Context, private val listener: Listener) : View(context) {

    interface Listener {
        fun onTap(tap: Tap)
        fun onSwipe(dir: Dir)
        fun onZone(zone: Zone)
    }

    enum class Dir { LEFT, RIGHT, UP, DOWN }
    enum class Zone { NEXT_KEYBOARD, SPACE, ENTER }

    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var tracking = false

    val keyW get() = width / 10f
    private val letterH get() = height * 0.8f
    private val keyH get() = letterH / 3f
    val rowAspect get() = keyH / keyW

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY
        textAlign = Paint.Align.CENTER
    }

    init {
        setBackgroundColor(Color.BLACK)
        // We do our own speech, so keep TalkBack from announcing this view on every touch.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isHapticFeedbackEnabled = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (resources.displayMetrics.density * 280).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> begin(e.x, e.y)
            MotionEvent.ACTION_MOVE -> track(e.x, e.y)
            MotionEvent.ACTION_UP -> end(useStart = true)
            MotionEvent.ACTION_CANCEL -> tracking = false
        }
        return true
    }

    override fun onHoverEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER -> begin(e.x, e.y)
            MotionEvent.ACTION_HOVER_MOVE -> if (tracking) track(e.x, e.y) else begin(e.x, e.y)
            MotionEvent.ACTION_HOVER_EXIT -> end(useStart = false)
        }
        return true
    }

    private fun begin(x: Float, y: Float) {
        startX = x; startY = y; lastX = x; lastY = y; tracking = true
    }

    private fun track(x: Float, y: Float) {
        lastX = x; lastY = y
    }

    private fun end(useStart: Boolean) {
        if (!tracking) return
        tracking = false
        val dx = lastX - startX
        val dy = lastY - startY
        val threshold = keyW * 1.5f

        if (abs(dx) >= threshold || abs(dy) >= threshold) {
            val dir = if (abs(dx) > abs(dy)) {
                if (dx > 0) Dir.RIGHT else Dir.LEFT
            } else {
                if (dy > 0) Dir.DOWN else Dir.UP
            }
            listener.onSwipe(dir)
            return
        }

        // Finger-down position is most accurate for touch; lift position for TalkBack.
        val x = if (useStart) startX else lastX
        val y = if (useStart) startY else lastY

        if (y > letterH) {
            val zone = when {
                x < width / 3f -> Zone.NEXT_KEYBOARD
                x < width * 2f / 3f -> Zone.SPACE
                else -> Zone.ENTER
            }
            listener.onZone(zone)
        } else {
            listener.onTap(Tap(x / keyW, y / keyW))
        }
    }

    // Faint letters so sighted testers can see the layout. Blind users don't need it.
    override fun onDraw(canvas: Canvas) {
        paint.textSize = keyH * 0.35f
        val rows = listOf("qwertyuiop" to 0f, "asdfghjkl" to 0.5f, "zxcvbnm" to 1.5f)
        rows.forEachIndexed { r, (letters, offset) ->
            letters.forEachIndexed { i, c ->
                val cx = (offset + i + 0.5f) * keyW
                val cy = (r + 0.5f) * keyH + paint.textSize / 3f
                canvas.drawText(c.toString(), cx, cy, paint)
            }
        }
        paint.textSize = (height - letterH) * 0.3f
        val zy = letterH + (height - letterH) / 2f + paint.textSize / 3f
        canvas.drawText("next kb", width / 6f, zy, paint)
        canvas.drawText("space", width / 2f, zy, paint)
        canvas.drawText("enter", width * 5f / 6f, zy, paint)
    }
}

package org.schabi.newpipe.ringtone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.appcompat.R as AppCompatR
import kotlin.math.abs
import org.schabi.newpipe.util.ThemeHelper

/**
 * Draws how loud a song is over time, with a handle at each end of the chosen part. The handles can
 * be dragged; a tap plays from that place.
 */
class WaveformView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** How loud each stretch of the song is, on any scale. */
    val loudness = FloatArray(200)

    var range: ClipRange? = null
        set(value) {
            field = value
            invalidate()
        }

    /** Where the song is playing, or a negative number while it is not. */
    var playhead = -1L
        set(value) {
            field = value
            invalidate()
        }

    var onRangeChanged: () -> Unit = {}
    var onPlaceTapped: (Long) -> Unit = {}

    private enum class Handle { START, END }

    private val density = resources.displayMetrics.density
    private val gripRadius = 12 * density
    private val touchReach = 32 * density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val chosenColor =
        ThemeHelper.resolveColorFromAttr(context, AppCompatR.attr.colorAccent)
    private val barPaint = Paint()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2 * density }

    private var dragged: Handle? = null
    private var moved = false
    private var downX = 0f

    private fun xOf(millis: Long): Float {
        val duration = range?.durationMillis ?: return gripRadius
        return gripRadius + millis.toFloat() / duration * (width - 2 * gripRadius)
    }

    private fun millisAt(x: Float): Long {
        val duration = range?.durationMillis ?: return 0
        val share = (x - gripRadius) / (width - 2 * gripRadius)
        return (share.coerceIn(0f, 1f) * duration).toLong()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val clip = range ?: return
        val barWidth = (width - 2 * gripRadius) / loudness.size
        val middle = height / 2f
        val tallest = middle - 2 * gripRadius
        val loudest = loudness.max().coerceAtLeast(1f)
        for (i in loudness.indices) {
            val time = clip.durationMillis * i / loudness.size
            barPaint.color = if (time in clip.start until clip.end) chosenColor else Color.GRAY
            val size = maxOf(loudness[i] / loudest * tallest, density)
            val x = gripRadius + i * barWidth
            canvas.drawRect(x, middle - size, x + barWidth * 0.7f, middle + size, barPaint)
        }

        // one grip on top and one at the bottom, so they stay apart when the part is short
        linePaint.color = chosenColor
        val start = xOf(clip.start)
        canvas.drawLine(start, gripRadius, start, height.toFloat(), linePaint)
        canvas.drawCircle(start, gripRadius, gripRadius, linePaint)
        val end = xOf(clip.end)
        canvas.drawLine(end, 0f, end, height - gripRadius, linePaint)
        canvas.drawCircle(end, height - gripRadius, gripRadius, linePaint)

        if (playhead >= 0) {
            linePaint.color = Color.RED
            val x = xOf(playhead)
            canvas.drawLine(x, 0f, x, height.toFloat(), linePaint)
        }
    }

    private fun handleNear(x: Float, y: Float): Handle? {
        val clip = range ?: return null
        val nearStart = abs(x - xOf(clip.start)) <= touchReach
        val nearEnd = abs(x - xOf(clip.end)) <= touchReach
        return when {
            // both within reach: take the one whose grip is on this side
            nearStart && nearEnd -> if (y < height / 2f) Handle.START else Handle.END

            nearStart -> Handle.START

            nearEnd -> Handle.END

            else -> null
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val clip = range ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                moved = false
                dragged = handleNear(event.x, event.y)
                // keep the page from scrolling away under the finger
                parent.requestDisallowInterceptTouchEvent(dragged != null)
            }

            MotionEvent.ACTION_MOVE -> {
                moved = moved || abs(event.x - downX) > touchSlop
                if (moved && dragged != null) {
                    if (dragged == Handle.START) {
                        clip.moveStart(millisAt(event.x))
                    } else {
                        clip.moveEnd(millisAt(event.x))
                    }
                    onRangeChanged()
                    invalidate()
                }
            }

            MotionEvent.ACTION_UP -> if (!moved) {
                performClick()
                onPlaceTapped(millisAt(event.x))
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

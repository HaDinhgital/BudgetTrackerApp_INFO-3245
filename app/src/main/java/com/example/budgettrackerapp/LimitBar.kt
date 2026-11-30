package com.example.budgettrackerapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat

/**
 * A category limit bar we draw ourselves, because the built-in progress bar can't show stripes.
 *
 *  - Up to 100%: a normal bar, filled in [setProgress]'s color.
 *  - Over 100%: the whole bar is used. The left part (up to the limit) is solid red, then a
 *    small gap marks where the limit was, and the right part (the overspend) has light red
 *    diagonal stripes. The more you overspend, the bigger the striped part.
 *
 * Use it in XML like any view, with a fixed height, e.g. android:layout_height="8dp".
 */
class LimitBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    // "Paints" describe how to draw (color, line width). Created once, reused on every draw.
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.track)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.over_stripe)
        strokeWidth = dp(3f)
    }
    private val roundedShape = Path()

    /** spent ÷ limit. 0.5 = half used, 1.0 = limit reached, 1.2 = 20% over. */
    private var fraction = 0f

    /** Updates the bar. [fraction] is spent ÷ limit (can be more than 1). */
    fun setProgress(fraction: Float, @ColorInt color: Int) {
        this.fraction = fraction.coerceAtLeast(0f)
        fillPaint.color = color
        invalidate()  // ask Android to call onDraw again
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2

        // Everything is drawn inside a rounded "pill" shape, so both ends stay rounded.
        roundedShape.reset()
        roundedShape.addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(roundedShape)

        // 1. The grey track (the empty bar)
        canvas.drawRect(0f, 0f, w, h, trackPaint)

        if (fraction <= 1f) {
            // 2a. Normal case: fill from the left up to the percent used.
            canvas.drawRoundRect(0f, 0f, w * fraction, h, radius, radius, fillPaint)
        } else {
            // 2b. Over the limit: the limit sits at (1 / fraction) of the width.
            val limitX = w / fraction
            canvas.drawRect(0f, 0f, limitX, h, fillPaint)  // solid red up to the limit

            // Light red diagonal stripes from just after the limit to the right end.
            val stripesStart = limitX + dp(2f)  // small gap so the limit point is visible
            canvas.save()
            canvas.clipRect(stripesStart, 0f, w, h)
            val spacing = dp(7f)
            var x = stripesStart - h
            while (x < w) {
                canvas.drawLine(x, h, x + h, 0f, stripePaint)  // one "/" stripe
                x += spacing
            }
            canvas.restore()
        }
        canvas.restore()
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density
}

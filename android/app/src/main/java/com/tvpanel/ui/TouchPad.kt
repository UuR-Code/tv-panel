package com.tvpanel.ui

import com.tvpanel.str
import com.tvpanel.R
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.TextView
import kotlin.math.abs

/** Kaydırınca yön tuşu, dokununca OK gönderir. */
@SuppressLint("ViewConstructor")
class TouchPad(context: Context, private val onKey: (Int) -> Unit) : TextView(context) {
    private var startX = 0f
    private var startY = 0f

    init {
        text = str(R.string.touchpad_hint)
        gravity = Gravity.CENTER
        setTextColor(Color.LTGRAY)
        isClickable = true
        background = GradientDrawable().apply {
            setColor(Color.rgb(45, 45, 52))
            cornerRadius = 48f
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                // Kaydırma sırasında sayfa hareket etmesin.
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - startX
                val dy = event.y - startY
                val threshold = 32 * resources.displayMetrics.density
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onKey(
                    when {
                        abs(dx) < threshold && abs(dy) < threshold -> OK
                        abs(dx) > abs(dy) -> if (dx > 0) RIGHT else LEFT
                        else -> if (dy > 0) DOWN else UP
                    },
                )
            }
        }
        return true
    }

    private companion object {
        const val UP = 19
        const val DOWN = 20
        const val LEFT = 21
        const val RIGHT = 22
        const val OK = 23
    }
}

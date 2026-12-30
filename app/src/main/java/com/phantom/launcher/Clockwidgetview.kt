package com.phantom.launcher

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ClockWidgetView(ctx: Context) : TextView(ctx) {

    var onEditRequest: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    init {
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        setPadding(24, 24, 24, 8)
        setOnLongClickListener {
            onEditRequest?.invoke()
            true
        }
    }

    fun refresh() {
        textSize = WidgetPrefs.clockSize
        setTextColor(WidgetPrefs.clockColor)
        val pattern = when {
            WidgetPrefs.use24Hour && WidgetPrefs.showSeconds -> "HH:mm:ss"
            WidgetPrefs.use24Hour -> "HH:mm"
            WidgetPrefs.showSeconds -> "h:mm:ss a"
            else -> "h:mm a"
        }
        text = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.post(ticker)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }
}

package com.phantom.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class InfoWidgetView(ctx: Context) : LinearLayout(ctx) {

    var onSearchClick: (() -> Unit)? = null
    var onEditRequest: (() -> Unit)? = null

    private val dateText = TextView(ctx)
    private val batteryText = TextView(ctx)
    private val searchBar = TextView(ctx)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(48, 0, 48, 16)

        dateText.apply {
            gravity = Gravity.CENTER
            textSize = 16f
            setTextColor(Color.WHITE)
        }
        batteryText.apply {
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(0, 4, 0, 0)
        }
        searchBar.apply {
            text = "  🔍  Apps search karo"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(40, 28, 40, 28)
            background = GradientDrawable().apply {
                cornerRadius = 60f
                setColor(0xE6FFFFFF.toInt())
            }
            setOnClickListener { onSearchClick?.invoke() }
        }

        addView(dateText)
        addView(batteryText)
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.topMargin = 24
        addView(searchBar, lp)

        setOnLongClickListener { onEditRequest?.invoke(); true }
        refresh()
    }

    fun refresh() {
        dateText.visibility = if (WidgetPrefs.showDate) View.VISIBLE else View.GONE
        batteryText.visibility = if (WidgetPrefs.showBattery) View.VISIBLE else View.GONE
        searchBar.visibility = if (WidgetPrefs.showSearch) View.VISIBLE else View.GONE

        dateText.text = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())

        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (level >= 0) {
            batteryText.text = "🔋 ${level * 100 / scale}%"
        }
    }
}

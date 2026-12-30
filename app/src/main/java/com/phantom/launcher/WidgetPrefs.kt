package com.phantom.launcher

import android.content.Context

object WidgetPrefs {
    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    var clockSize: Float = 64f
    var clockColor: Int = 0xFFFFFFFF.toInt()
    var use24Hour: Boolean = false
    var showSeconds: Boolean = false
    var showDate: Boolean = true
    var showBattery: Boolean = true
    var showSearch: Boolean = true
    var pageCount: Int = 2

    fun load(ctx: Context) {
        val p = prefs(ctx)
        clockSize = p.getFloat("clockSize", 64f)
        clockColor = p.getInt("clockColor", 0xFFFFFFFF.toInt())
        use24Hour = p.getBoolean("use24Hour", false)
        showSeconds = p.getBoolean("showSeconds", false)
        showDate = p.getBoolean("showDate", true)
        showBattery = p.getBoolean("showBattery", true)
        showSearch = p.getBoolean("showSearch", true)
        pageCount = p.getInt("pageCount", 2)
    }

    fun save(ctx: Context) {
        prefs(ctx).edit()
            .putFloat("clockSize", clockSize)
            .putInt("clockColor", clockColor)
            .putBoolean("use24Hour", use24Hour)
            .putBoolean("showSeconds", showSeconds)
            .putBoolean("showDate", showDate)
            .putBoolean("showBattery", showBattery)
            .putBoolean("showSearch", showSearch)
            .putInt("pageCount", pageCount)
            .apply()
    }
}

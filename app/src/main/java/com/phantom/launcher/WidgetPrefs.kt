package com.phantom.launcher

import android.content.Context

object WidgetPrefs {
    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    var currentPage: Int = 0
    var pageCount: Int = 2
    var use24Hour: Boolean = false
    var showSeconds: Boolean = false

    private val clockSizes = FloatArray(5) { 64f }
    private val clockColors = IntArray(5) { 0xFFFFFFFF.toInt() }
    private val showDates = BooleanArray(5) { true }
    private val showBatteries = BooleanArray(5) { true }
    private val showSearches = BooleanArray(5) { true }
    private val showClocks = BooleanArray(5) { true }

    private val p: Int get() = currentPage.coerceIn(0, 4)

    var clockSize: Float
        get() = clockSizes[p]
        set(v) { clockSizes[p] = v }
    var clockColor: Int
        get() = clockColors[p]
        set(v) { clockColors[p] = v }
    var showDate: Boolean
        get() = showDates[p]
        set(v) { showDates[p] = v }
    var showBattery: Boolean
        get() = showBatteries[p]
        set(v) { showBatteries[p] = v }
    var showSearch: Boolean
        get() = showSearches[p]
        set(v) { showSearches[p] = v }
    var showClock: Boolean
        get() = showClocks[p]
        set(v) { showClocks[p] = v }

    fun load(ctx: Context) {
        val sp = prefs(ctx)
        pageCount = sp.getInt("pageCount", 2)
        use24Hour = sp.getBoolean("use24Hour", false)
        showSeconds = sp.getBoolean("showSeconds", false)
        for (i in 0 until 5) {
            clockSizes[i] = sp.getFloat("clockSize_p$i", 64f)
            clockColors[i] = sp.getInt("clockColor_p$i", 0xFFFFFFFF.toInt())
            showDates[i] = sp.getBoolean("showDate_p$i", true)
            showBatteries[i] = sp.getBoolean("showBattery_p$i", true)
            showSearches[i] = sp.getBoolean("showSearch_p$i", true)
            showClocks[i] = sp.getBoolean("showClock_p$i", true)
        }
    }

    fun save(ctx: Context) {
        val e = prefs(ctx).edit()
            .putInt("pageCount", pageCount)
            .putBoolean("use24Hour", use24Hour)
            .putBoolean("showSeconds", showSeconds)
        for (i in 0 until 5) {
            e.putFloat("clockSize_p$i", clockSizes[i])
            e.putInt("clockColor_p$i", clockColors[i])
            e.putBoolean("showDate_p$i", showDates[i])
            e.putBoolean("showBattery_p$i", showBatteries[i])
            e.putBoolean("showSearch_p$i", showSearches[i])
            e.putBoolean("showClock_p$i", showClocks[i])
        }
        e.apply()
    }
}

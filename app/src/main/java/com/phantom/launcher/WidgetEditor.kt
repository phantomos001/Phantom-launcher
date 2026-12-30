package com.phantom.launcher

import android.app.AlertDialog
import android.content.Context

object WidgetEditor {

    private val colors = intArrayOf(
        0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFD54F.toInt(),
        0xFF4FC3F7.toInt(), 0xFFAED581.toInt(), 0xFFF48FB1.toInt()
    )
    private val colorNames = arrayOf("Safed", "Kaala", "Peela", "Neela", "Hara", "Gulabi")

    fun show(ctx: Context, onChanged: () -> Unit) {
        val sizeLabel = "Size: ${WidgetPrefs.clockSize.toInt()} (tap = bada, lamba = chhota)"
        val items = arrayOf(
            "Time size bada karo",
            "Time size chhota karo",
            "Time ka color badlo",
            if (WidgetPrefs.use24Hour) "12-hour format karo" else "24-hour format karo",
            if (WidgetPrefs.showSeconds) "Seconds band karo" else "Seconds chalu karo",
            if (WidgetPrefs.showDate) "Date widget chhupao" else "Date widget dikhao",
            if (WidgetPrefs.showBattery) "Battery widget chhupao" else "Battery widget dikhao",
            if (WidgetPrefs.showSearch) "Search bar chhupao" else "Search bar dikhao",
            "Page add karo (abhi ${WidgetPrefs.pageCount})",
            "Page kam karo",
            "Ho gaya"
        )
        AlertDialog.Builder(ctx)
            .setTitle("Widget edit karo")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> WidgetPrefs.clockSize = (WidgetPrefs.clockSize + 8f).coerceAtMost(120f)
                    1 -> WidgetPrefs.clockSize = (WidgetPrefs.clockSize - 8f).coerceAtLeast(28f)
                    2 -> {
                        val i = colors.indexOf(WidgetPrefs.clockColor)
                        WidgetPrefs.clockColor = colors[(i + 1) % colors.size]
                    }
                    3 -> WidgetPrefs.use24Hour = !WidgetPrefs.use24Hour
                    4 -> WidgetPrefs.showSeconds = !WidgetPrefs.showSeconds
                    5 -> WidgetPrefs.showDate = !WidgetPrefs.showDate
                    6 -> WidgetPrefs.showBattery = !WidgetPrefs.showBattery
                    7 -> WidgetPrefs.showSearch = !WidgetPrefs.showSearch
                    8 -> WidgetPrefs.pageCount = (WidgetPrefs.pageCount + 1).coerceAtMost(5)
                    9 -> WidgetPrefs.pageCount = (WidgetPrefs.pageCount - 1).coerceAtLeast(1)
                }
                WidgetPrefs.save(ctx)
                onChanged()
                if (which != 10) show(ctx, onChanged)
            }
            .show()
    }
}

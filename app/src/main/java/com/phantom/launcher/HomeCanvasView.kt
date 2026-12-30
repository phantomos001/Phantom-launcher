package com.phantom.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot

class HomeCanvasView(context: Context) : View(context) {

    var onOpenApp: ((AppInfo) -> Unit)? = null
    var onHaptic: ((Long) -> Unit)? = null
    var onRequestContextMenu: ((AppInfo) -> Unit)? = null
    var onDismissContextMenu: (() -> Unit)? = null

    private data class Placed(val app: AppInfo, var x: Float, var y: Float)

    private val items = mutableListOf<Placed>()
    private var allApps: List<AppInfo> = emptyList()
    private var defaultPkgs: List<String> = emptyList()
    private var loaded = false

    private var pressing: Placed? = null
    private var dragging: Placed? = null
    private var longPressed = false
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var dragOffX = 0f
    private var dragOffY = 0f

    private val handler = Handler(Looper.getMainLooper())
    private val longPressRunnable = Runnable {
        val p = pressing ?: return@Runnable
        if (dragging == null) {
            longPressed = true
            onHaptic?.invoke(25L)
            onRequestContextMenu?.invoke(p.app)
        }
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = dp(12).toFloat()
        setShadowLayer(4f, 0f, 2f, Color.argb(160, 0, 0, 0))
    }
    private val pressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(45, 255, 255, 255)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun cell(): Float = dp(84).toFloat()
    private fun iconSize(): Float = dp(56).toFloat()

    fun syncApps(apps: List<AppInfo>, defaults: List<String>) {
        allApps = apps
        defaultPkgs = defaults
        if (!loaded) {
            loaded = true
            loadSaved()
            if (items.isEmpty()) {
                defaults.forEach { pkg ->
                    apps.firstOrNull { it.packageName == pkg }?.let {
                        items.add(Placed(it, -1f, -1f))
                    }
                }
            }
        } else {
            val valid = apps.map { it.packageName }.toSet()
            items.removeAll { it.app.packageName !in valid }
        }
        layoutDefaults()
        invalidate()
    }

    private fun layoutDefaults() {
        if (width == 0) return
        val cols = 4
        val c = cell()
        val startX = (width - cols * c) / 2f + c / 2f
        var index = 0
        for (p in items) {
            if (p.x < 0f || p.y < 0f) {
                val col = index % cols
                val row = index / cols
                p.x = startX + col * c
                p.y = dp(16) + c / 2f + row * (c + dp(10))
            }
            index++
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutDefaults()
    }

    fun dropFromDrawer(app: AppInfo, x: Float, y: Float) {
        val existing = items.firstOrNull { it.app.packageName == app.packageName }
        if (existing != null) {
            existing.x = clampX(x); existing.y = clampY(y)
        } else {
            items.add(Placed(app, clampX(x), clampY(y)))
        }
        save()
        invalidate()
    }

    fun removeApp(packageName: String) {
        items.removeAll { it.app.packageName == packageName }
        if (pressing?.app?.packageName == packageName) pressing = null
        if (dragging?.app?.packageName == packageName) dragging = null
        save()
        invalidate()
    }

    fun clearPress() {
        handler.removeCallbacks(longPressRunnable)
        pressing = null
        longPressed = false
        invalidate()
    }

    fun cancelTouch() {
        handler.removeCallbacks(longPressRunnable)
        pressing = null
        dragging = null
        longPressed = false
        invalidate()
    }

    fun isPressing(): Boolean = pressing != null
    fun isCurrentlyDragging(): Boolean = dragging != null

    private fun clampX(x: Float): Float =
        x.coerceIn(cell() / 2f, (width - cell() / 2f).coerceAtLeast(cell() / 2f))

    private fun clampY(y: Float): Float =
        y.coerceIn(cell() / 2f, (height - cell() / 2f).coerceAtLeast(cell() / 2f))

    private fun itemAt(x: Float, y: Float): Placed? =
        items.lastOrNull { abs(x - it.x) < cell() / 2f && abs(y - it.y) < cell() / 2f }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                downTime = event.eventTime
                longPressed = false
                pressing = itemAt(event.x, event.y)
                if (pressing != null) {
                    dragOffX = event.x - pressing!!.x
                    dragOffY = event.y - pressing!!.y
                    handler.postDelayed(longPressRunnable, 450L)
                    invalidate()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val p = pressing ?: return false
                val dist = hypot((event.x - downX).toDouble(), (event.y - downY).toDouble())
                if (dragging == null && dist > dp(12) && !longPressed) {
                    dragging = p
                    handler.removeCallbacks(longPressRunnable)
                    onHaptic?.invoke(15L)
                }
                if (dragging != null) {
                    p.x = clampX(event.x - dragOffX)
                    p.y = clampY(event.y - dragOffY)
                    invalidate()
                    return true
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                val p = pressing
                val wasDragging = dragging != null
                val wasLong = longPressed
                pressing = null; dragging = null; longPressed = false
                invalidate()
                if (event.action == MotionEvent.ACTION_UP && p != null) {
                    if (wasDragging) {
                        save()
                    } else if (!wasLong && event.eventTime - downTime < 400L) {
                        onOpenApp?.invoke(p.app)
                    }
                }
                return p != null
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val icon = iconSize()
        for (p in items) {
            val isActive = p == pressing || p == dragging
            val scale = if (isActive) 1.08f else 1f
            val size = icon * scale
            if (isActive) {
                canvas.drawRoundRect(
                    RectF(p.x - cell() / 2f + dp(4), p.y - cell() / 2f,
                        p.x + cell() / 2f - dp(4), p.y + cell() / 2f + dp(8)),
                    dp(18).toFloat(), dp(18).toFloat(), pressPaint
                )
            }
            try {
                p.app.icon.setBounds(
                    (p.x - size / 2f).toInt(), (p.y - size / 2f - dp(8)).toInt(),
                    (p.x + size / 2f).toInt(), (p.y + size / 2f - dp(8)).toInt()
                )
                p.app.icon.draw(canvas)
            } catch (_: Exception) {}
            var label = p.app.label
            while (label.length > 1 && labelPaint.measureText(label) > cell() - dp(6)) {
                label = label.dropLast(1)
            }
            if (label != p.app.label) label = label.dropLast(1) + "…"
            canvas.drawText(label, p.x, p.y + icon / 2f + dp(10), labelPaint)
        }
    }

    private fun save() {
        try {
            val data = items.joinToString(";") {
                "${it.app.packageName}:${it.x.toInt()}:${it.y.toInt()}"
            }
            context.getSharedPreferences("phantom_home", Context.MODE_PRIVATE)
                .edit().putString("placed", data).apply()
        } catch (_: Exception) {}
    }

    private fun loadSaved() {
        try {
            val data = context.getSharedPreferences("phantom_home", Context.MODE_PRIVATE)
                .getString("placed", null) ?: return
            if (data.isEmpty()) return
            data.split(";").forEach { part ->
                val bits = part.split(":")
                if (bits.size == 3) {
                    allApps.firstOrNull { it.packageName == bits[0] }?.let { app ->
                        items.add(Placed(app, bits[1].toFloat(), bits[2].toFloat()))
                    }
                }
            }
        } catch (_: Exception) {}
    }
}

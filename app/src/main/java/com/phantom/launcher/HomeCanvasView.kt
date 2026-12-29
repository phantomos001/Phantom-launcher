package com.phantom.launcher

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView

class HomeCanvasView(context: Context) : ViewGroup(context) {

    data class CanvasItem(
        val app: AppInfo,
        var col: Int,
        var row: Int,
        val root: LinearLayout,
        val card: MaterialCardView
    )

    private val prefs = context.getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE)
    private val items = mutableListOf<CanvasItem>()
    private val cols = 4
    private var rows = 5
    private var cellW = 0f
    private var cellH = 0f
    private val padSide = dp(10f)
    private val padTop = dp(4f)
    private val bouncy = OvershootInterpolator(2.2f)
    private val handler = Handler(Looper.getMainLooper())

    var onOpenApp: ((AppInfo) -> Unit)? = null
    var onHaptic: ((Long) -> Unit)? = null

    private var pressedItem: CanvasItem? = null
    private var draggingItem: CanvasItem? = null
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false

    private val longPressRunnable = Runnable {
        val item = pressedItem ?: return@Runnable
        isDragging = true
        draggingItem = item
        bringChildToFront(item.root)
        item.root.animate()
            .scaleX(1.18f).scaleY(1.18f).alpha(0.92f)
            .setDuration(120L).setInterpolator(bouncy).start()
        onHaptic?.invoke(20L)
    }

    init {
        clipChildren = false
        clipToPadding = false
        setWillNotDraw(false)
    }

    fun isCurrentlyDragging(): Boolean = isDragging || draggingItem != null

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun syncApps(allApps: List<AppInfo>, defaultPkgs: List<String>) {
        val savedPinned = prefs.getStringSet("pinned_apps", null)
        val targetPkgs = if (savedPinned != null) savedPinned.toList() else defaultPkgs
        if (savedPinned == null && defaultPkgs.isNotEmpty()) {
            prefs.edit().putStringSet("pinned_apps", defaultPkgs.toSet()).apply()
        }

        val existingMap = items.associateBy { it.app.packageName }.toMutableMap()
        val newItems = mutableListOf<CanvasItem>()
        val occupied = mutableSetOf<Pair<Int, Int>>()

        for (pkg in targetPkgs) {
            val app = allApps.firstOrNull { it.packageName == pkg } ?: continue
            val existing = existingMap.remove(pkg)
            if (existing != null) {
                var c = existing.col.coerceIn(0, cols - 1)
                var r = existing.row.coerceIn(0, rows - 1)
                if (occupied.contains(c to r)) {
                    val free = findFreeSlot(occupied)
                    c = free.first; r = free.second
                    existing.col = c; existing.row = r
                    savePos(pkg, c, r)
                }
                occupied.add(c to r)
                newItems.add(existing)
            } else {
                val pos = loadPos(pkg)
                var c = pos?.first ?: -1
                var r = pos?.second ?: -1
                if (c !in 0 until cols || r !in 0 until rows || occupied.contains(c to r)) {
                    val free = findFreeSlot(occupied)
                    c = free.first; r = free.second
                }
                occupied.add(c to r)
                val created = createItemView(app, c, r)
                addView(created.root)
                newItems.add(created)
                savePos(pkg, c, r)
            }
        }

        for (old in existingMap.values) removeView(old.root)
        items.clear()
        items.addAll(newItems)
        saveAllPinned()
        requestLayout()
    }

    private fun findFreeSlot(occupied: Set<Pair<Int, Int>>): Pair<Int, Int> {
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (!occupied.contains(c to r)) return c to r
            }
        }
        return 0 to 0
    }

    fun dropFromDrawer(app: AppInfo, canvasX: Float, canvasY: Float) {
        val col = ((canvasX - padSide) / cellW.coerceAtLeast(1f)).toInt().coerceIn(0, cols - 1)
        val row = ((canvasY - padTop) / cellH.coerceAtLeast(1f)).toInt().coerceIn(0, rows - 1)

        val existing = items.firstOrNull { it.app.packageName == app.packageName }
        if (existing != null) {
            val occupied = items.firstOrNull { it !== existing && it.col == col && it.row == row }
            if (occupied != null) {
                val oldC = existing.col; val oldR = existing.row
                occupied.col = oldC; occupied.row = oldR
                savePos(occupied.app.packageName, oldC, oldR)
            }
            existing.col = col; existing.row = row
            savePos(app.packageName, col, row)
            saveAllPinned()
            requestLayout()
            existing.root.post { bounceItem(existing) }
            onHaptic?.invoke(20L)
            return
        }

        val occupied = items.firstOrNull { it.col == col && it.row == row }
        val newItem = createItemView(app, col, row)
        addView(newItem.root)
        items.add(newItem)

        if (occupied != null) {
            val used = items.map { it.col to it.row }.toSet()
            val free = findFreeSlot(used)
            occupied.col = free.first; occupied.row = free.second
            savePos(occupied.app.packageName, occupied.col, occupied.row)
        }

        savePos(app.packageName, col, row)
        saveAllPinned()
        requestLayout()
        newItem.root.scaleX = 0.3f; newItem.root.scaleY = 0.3f
        newItem.root.animate().scaleX(1f).scaleY(1f).setDuration(320L).setInterpolator(bouncy).start()
        onHaptic?.invoke(24L)
    }

    private fun createItemView(app: AppInfo, col: Int, row: Int): CanvasItem {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            setPadding(dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt())
        }

        val card = MaterialCardView(context).apply {
            radius = dp(16f)
            cardElevation = dp(5f)
            setCardBackgroundColor(0x2AFFFFFF)
            strokeWidth = dp(1f).toInt()
            strokeColor = 0x44FFFFFF
        }

        val iv = ImageView(context).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = dp(6f).toInt()
            setPadding(pad, pad, pad, pad)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        card.addView(iv)
        card.layoutParams = LinearLayout.LayoutParams(dp(48f).toInt(), dp(48f).toInt())

        val tv = TextView(context).apply {
            text = app.label
            setTextColor(Color.WHITE)
            textSize = 10f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(4f, 0f, 2f, 0x99000000.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2f).toInt() }
        }

        root.addView(card)
        root.addView(tv)
        return CanvasItem(app, col, row, root, card)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)

        cellW = ((w - padSide * 2) / cols).coerceAtLeast(dp(56f))
        val minCellH = dp(72f)
        rows = ((h - padTop) / minCellH).toInt().coerceIn(3, 5)
        cellH = ((h - padTop) / rows).coerceAtLeast(minCellH)

        // Out-of-bounds items ko safely relocate karo
        var changed = false
        val used = mutableSetOf<Pair<Int, Int>>()
        for (item in items) {
            var c = item.col.coerceIn(0, cols - 1)
            var r = item.row.coerceIn(0, rows - 1)
            if (used.contains(c to r)) {
                val free = findFreeSlot(used)
                c = free.first; r = free.second
            }
            if (c != item.col || r != item.row) {
                item.col = c; item.row = r
                savePos(item.app.packageName, c, r)
                changed = true
            }
            used.add(c to r)
        }
        if (changed) saveAllPinned()

        val cw = cellW.toInt()
        val ch = cellH.toInt()
        for (i in 0 until childCount) {
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (item in items) {
            val x = (padSide + item.col * cellW).toInt()
            val y = (padTop + item.row * cellH).toInt()
            val v = item.root
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y
                isDragging = false
                pressedItem = findItemAt(event.x, event.y)
                pressedItem?.let { handler.postDelayed(longPressRunnable, 230L) }
            }
            MotionEvent.ACTION_MOVE -> {
                val item = draggingItem
                if (item != null) {
                    item.root.translationX = event.x - downX
                    item.root.translationY = event.y - downY
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                val dragged = draggingItem
                if (dragged != null) {
                    if (event.action == MotionEvent.ACTION_UP) {
                        finishDrag(dragged, event.x, event.y)
                    } else {
                        dragged.root.translationX = 0f
                        dragged.root.translationY = 0f
                        dragged.root.scaleX = 1f
                        dragged.root.scaleY = 1f
                        dragged.root.alpha = 1f
                    }
                    draggingItem = null
                } else {
                    val tapped = pressedItem
                    if (event.action == MotionEvent.ACTION_UP && tapped != null && !isDragging) {
                        bounceItem(tapped)
                        onOpenApp?.invoke(tapped.app)
                    }
                }
                pressedItem = null
                isDragging = false
            }
        }
        return true
    }

    private fun finishDrag(item: CanvasItem, upX: Float, upY: Float) {
        val dx = upX - downX
        val dy = upY - downY
        val centerX = item.root.left + dx + item.root.width / 2f
        val centerY = item.root.top + dy + item.root.height / 2f

        item.root.translationX = 0f
        item.root.translationY = 0f
        item.root.scaleX = 1f
        item.root.scaleY = 1f
        item.root.alpha = 1f

        if (centerY < -30f || centerY > height + 30f) {
            items.remove(item)
            removeView(item.root)
            saveAllPinned()
            onHaptic?.invoke(20L)
            requestLayout()
            return
        }

        val newCol = ((centerX - padSide) / cellW.coerceAtLeast(1f)).toInt().coerceIn(0, cols - 1)
        val newRow = ((centerY - padTop) / cellH.coerceAtLeast(1f)).toInt().coerceIn(0, rows - 1)

        val occupied = items.firstOrNull { it !== item && it.col == newCol && it.row == newRow }
        if (occupied != null) {
            val oldCol = item.col
            val oldRow = item.row
            occupied.col = oldCol
            occupied.row = oldRow
            savePos(occupied.app.packageName, oldCol, oldRow)
        }

        item.col = newCol
        item.row = newRow
        savePos(item.app.packageName, newCol, newRow)
        saveAllPinned()

        requestLayout()
        item.root.post { bounceItem(item) }
        onHaptic?.invoke(18L)
    }

    private fun bounceItem(item: CanvasItem) {
        item.root.animate().cancel()
        item.root.scaleX = 0.86f
        item.root.scaleY = 0.86f
        item.root.animate()
            .scaleX(1.08f).scaleY(1.08f).setDuration(110L).setInterpolator(bouncy)
            .withEndAction {
                item.root.animate()
                    .scaleX(1f).scaleY(1f).setDuration(170L).setInterpolator(bouncy).start()
            }.start()
    }

    private fun findItemAt(x: Float, y: Float): CanvasItem? {
        for (item in items.reversed()) {
            val v = item.root
            if (x >= v.left && x <= v.right && y >= v.top && y <= v.bottom) return item
        }
        return null
    }

    private fun savePos(pkg: String, col: Int, row: Int) {
        prefs.edit().putString("pos_$pkg", "$col,$row").apply()
    }

    private fun loadPos(pkg: String): Pair<Int, Int>? {
        val raw = prefs.getString("pos_$pkg", null) ?: return null
        val parts = raw.split(",")
        if (parts.size != 2) return null
        val c = parts[0].toIntOrNull() ?: return null
        val r = parts[1].toIntOrNull() ?: return null
        return c to r
    }

    private fun saveAllPinned() {
        prefs.edit().putStringSet("pinned_apps", items.map { it.app.packageName }.toSet()).apply()
    }
}

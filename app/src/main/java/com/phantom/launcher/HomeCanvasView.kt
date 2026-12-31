package com.phantom.launcher

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import kotlin.math.hypot

class HomeCanvasView(context: Context) : ViewGroup(context) {
    data class CanvasItem(
        val app: AppInfo,
        var col: Int,
        var row: Int,
        val root: LinearLayout,
        val card: MaterialCardView
    )

    private val prefs = context.getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE)
    var currentPage = 0
    private var allAppsCache: List<AppInfo> = emptyList()
    private var defaultCache: List<String> = emptyList()
    private val items = mutableListOf<CanvasItem>()
    private val cols = 4
    private var rows = 5
    private var cellW = 0f
    private var cellH = 0f
    private val padSide = dp(10f)
    private val padTop = dp(6f)
    private val softSpring = PathInterpolator(0.34f, 1.56f, 0.64f, 1f)
    private val bouncy = OvershootInterpolator(1.3f)
    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val HOLD_MS = 800L

    var onOpenApp: ((AppInfo) -> Unit)? = null
    var onHaptic: ((Long) -> Unit)? = null
    var onRequestContextMenu: ((AppInfo) -> Unit)? = null
    var onDismissContextMenu: (() -> Unit)? = null

    private var pressed: CanvasItem? = null
    private var dragging: CanvasItem? = null
    private var longPressFired = false
    private var menuShown = false
    private var downX = 0f
    private var downY = 0f

    private val longPress = Runnable {
        val item = pressed ?: return@Runnable
        longPressFired = true
        dragging = item
        menuShown = true
        bringChildToFront(item.root)
        item.card.cardElevation = dp(10f)
        item.root.animate().cancel()
        item.root.animate()
            .scaleX(1.14f).scaleY(1.14f).alpha(0.96f)
            .setDuration(140L).setInterpolator(bouncy).start()
        onHaptic?.invoke(30L)
        onRequestContextMenu?.invoke(item.app)
    }

    init {
        clipChildren = false
        clipToPadding = false
        setWillNotDraw(false)
    }

    fun setPage(page: Int) {
        if (page == currentPage) return
        currentPage = page
        cancelTouch()
        if (allAppsCache.isNotEmpty()) syncApps(allAppsCache, emptyList())
    }

    fun isCurrentlyDragging(): Boolean = dragging != null
    fun isPressing(): Boolean = pressed != null || dragging != null

    fun dismissContextMenuState() {
        handler.removeCallbacks(longPress)
        pressed?.let { resetItem(it) }
        dragging?.let { resetItem(it) }
        pressed = null; dragging = null; longPressFired = false; menuShown = false
    }

    fun cancelTouch() {
        handler.removeCallbacks(longPress)
        dragging?.let { resetItem(it) }
        pressed?.let { resetItem(it) }
        dragging = null; pressed = null; longPressFired = false; menuShown = false
    }

    fun clearPress() {
        dismissContextMenuState()
        cancelTouch()
    }

    private fun resetItem(it: CanvasItem) {
        it.root.animate().cancel()
        it.root.translationX = 0f; it.root.translationY = 0f
        it.root.scaleX = 1f; it.root.scaleY = 1f; it.root.alpha = 1f
        it.card.cardElevation = dp(5f)
    }

    fun removeAppFromHome(pkg: String) {
        val item = items.firstOrNull { it.app.packageName == pkg } ?: return
        items.remove(item)
        removeView(item.root)
        saveAllPinned()
        requestLayout()
        onHaptic?.invoke(16L)
    }

    fun removeApp(pkg: String) {
        removeAppFromHome(pkg)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun syncApps(allApps: List<AppInfo>, defaultPkgs: List<String>) {
        allAppsCache = allApps
        if (defaultPkgs.isNotEmpty()) defaultCache = defaultPkgs
        val orderStr = prefs.getString("pinned_order_p$currentPage", null)
        val target = if (orderStr != null) orderStr.split("|").filter { it.isNotBlank() }
            else if (currentPage == 0) defaultCache else emptyList()
        if (orderStr == null && currentPage == 0 && defaultCache.isNotEmpty()) {
            prefs.edit().putString("pinned_order_p0", defaultCache.joinToString("|")).apply()
        }

        val oldMap = items.associateBy { it.app.packageName }.toMutableMap()
        val newItems = mutableListOf<CanvasItem>()
        val occupied = mutableSetOf<Pair<Int, Int>>()

        for (pkg in target) {
            val app = allApps.firstOrNull { it.packageName == pkg } ?: continue
            val existing = oldMap.remove(pkg)
            if (existing != null) {
                var c = existing.col.coerceIn(0, cols - 1)
                var r = existing.row.coerceIn(0, rows - 1)
                if (occupied.contains(c to r)) {
                    val f = findFreeSlot(occupied)
                    c = f.first; r = f.second
                    existing.col = c; existing.row = r
                    savePos(pkg, c, r)
                }
                occupied.add(c to r)
                newItems.add(existing)
                existing.root.alpha = 1f
                existing.root.scaleX = 1f
                existing.root.scaleY = 1f
                existing.root.translationY = 0f
            } else {
                val pos = loadPos(pkg)
                var c = pos?.first ?: -1
                var r = pos?.second ?: -1
                if (c !in 0 until cols || r !in 0 until rows || occupied.contains(c to r)) {
                    val f = findFreeSlot(occupied)
                    c = f.first; r = f.second
                }
                occupied.add(c to r)
                val created = createItemView(app, c, r)
                addView(created.root)
                newItems.add(created)
                savePos(pkg, c, r)
                created.root.alpha = 0f
                created.root.scaleX = 0.88f
                created.root.scaleY = 0.88f
                created.root.translationY = 14f
                val delay = (newItems.size - 1) * 20L
                created.root.post {
                    created.root.animate()
                        .alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                        .setStartDelay(delay).setDuration(320L).setInterpolator(softSpring).start()
                }
            }
        }
        for (old in oldMap.values) removeView(old.root)
        items.clear()
        items.addAll(newItems)
        saveAllPinned()
        requestLayout()
    }

    private fun findFreeSlot(occ: Set<Pair<Int, Int>>): Pair<Int, Int> {
        for (r in 0 until rows) for (c in 0 until cols) if (!occ.contains(c to r)) return c to r
        return 0 to 0
    }

    fun dropFromDrawer(app: AppInfo, x: Float, y: Float) {
        val col = ((x - padSide) / cellW.coerceAtLeast(1f)).toInt().coerceIn(0, cols - 1)
        val row = ((y - padTop) / cellH.coerceAtLeast(1f)).toInt().coerceIn(0, rows - 1)
        val existing = items.firstOrNull { it.app.packageName == app.packageName }
        if (existing != null) {
            val occ = items.firstOrNull { it !== existing && it.col == col && it.row == row }
            if (occ != null) {
                val oc = existing.col; val or = existing.row
                occ.col = oc; occ.row = or
                savePos(occ.app.packageName, oc, or)
            }
            existing.col = col; existing.row = row
            savePos(app.packageName, col, row)
            saveAllPinned()
            requestLayout()
            existing.root.post { bounceItem(existing) }
            onHaptic?.invoke(18L)
            return
        }
        val occ = items.firstOrNull { it.col == col && it.row == row }
        val created = createItemView(app, col, row)
        addView(created.root)
        items.add(created)
        if (occ != null) {
            val used = items.map { it.col to it.row }.toSet()
            val f = findFreeSlot(used)
            occ.col = f.first; occ.row = f.second
            savePos(occ.app.packageName, occ.col, occ.row)
        }
        savePos(app.packageName, col, row)
        saveAllPinned()
        requestLayout()
        created.root.scaleX = 0.4f
        created.root.scaleY = 0.4f
        created.root.alpha = 0f
        created.root.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(320L).setInterpolator(softSpring).start()
        onHaptic?.invoke(22L)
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
            radius = dp(17f)
            cardElevation = dp(5f)
            setCardBackgroundColor(0x22FFFFFF)
            strokeWidth = dp(1f).toInt()
            strokeColor = 0x3DFFFFFF
        }
        val iv = ImageView(context).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            scaleX = 1f; scaleY = 1f
            val pad = dp(5f).toInt()
            setPadding(pad, pad, pad, pad)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        card.addView(iv)
        card.layoutParams = LinearLayout.LayoutParams(dp(54f).toInt(), dp(54f).toInt())
        val tv = TextView(context).apply {
            text = app.label
            setTextColor(Color.WHITE)
            textSize = 10.5f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(4f, 0f, 2f, 0x99000000.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2f).toInt() }
        }
        root.addView(card)
        root.addView(tv)
        return CanvasItem(app, col, row, root, card)
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        cellW = ((w - padSide * 2) / cols).coerceAtLeast(dp(56f))
        val minH = dp(80f)
        rows = ((h - padTop) / minH).toInt().coerceIn(3, 5)
        cellH = ((h - padTop) / rows).coerceAtLeast(minH)

        var changed = false
        val used = mutableSetOf<Pair<Int, Int>>()
        for (item in items) {
            var c = item.col.coerceIn(0, cols - 1)
            var r = item.row.coerceIn(0, rows - 1)
            if (used.contains(c to r)) {
                val f = findFreeSlot(used)
                c = f.first; r = f.second
            }
            if (c != item.col || r != item.row) {
                item.col = c; item.row = r
                savePos(item.app.packageName, c, r)
                changed = true
            }
            used.add(c to r)
        }
        if (changed) saveAllPinned()
        val cw = cellW.toInt(); val ch = cellH.toInt()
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
            item.root.layout(x, y, x + item.root.measuredWidth, y + item.root.measuredHeight)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(longPress)
                downX = event.x; downY = event.y
                dragging = null; longPressFired = false; menuShown = false
                pressed = findItemAt(event.x, event.y)
                pressed?.let {
                    it.root.animate().cancel()
                    it.root.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90L).start()
                    handler.postDelayed(longPress, HOLD_MS)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val dist = hypot((event.x - downX).toDouble(), (event.y - downY).toDouble())
                val item = dragging
                if (item != null && longPressFired) {
                    if (dist > dp(14f)) {
                        if (menuShown) {
                            menuShown = false
                            onDismissContextMenu?.invoke()
                        }
                        item.root.translationX = event.x - downX
                        item.root.translationY = event.y - downY
                    }
                } else if (pressed != null) {
                    if (dist > dp(24f)) {
                        handler.removeCallbacks(longPress)
                        pressed?.let { resetItem(it) }
                        pressed = null
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                val dist = hypot((event.x - downX).toDouble(), (event.y - downY).toDouble())
                val dragged = dragging
                if (longPressFired && dragged != null) {
                    if (event.action == MotionEvent.ACTION_UP && dist <= dp(14f)) {
                        resetItem(dragged)
                    } else if (event.action == MotionEvent.ACTION_UP) {
                        if (menuShown) {
                            menuShown = false
                            onDismissContextMenu?.invoke()
                        }
                        finishDrag(dragged, event.x, event.y)
                    } else {
                        resetItem(dragged)
                        if (menuShown) {
                            menuShown = false
                            onDismissContextMenu?.invoke()
                        }
                    }
                    dragging = null
                } else if (pressed != null) {
                    val tapped = pressed
                    tapped?.let {
                        it.root.animate().cancel()
                        it.root.animate()
                            .scaleX(1f).scaleY(1f)
                            .setDuration(180L).setInterpolator(softSpring).start()
                        if (event.action == MotionEvent.ACTION_UP && !longPressFired) {
                            onOpenApp?.invoke(it.app)
                        }
                    }
                }
                pressed = null
                longPressFired = false
            }
        }
        return true
    }

    private fun finishDrag(item: CanvasItem, upX: Float, upY: Float) {
        val centerX = item.root.left + (upX - downX) + item.root.width / 2f
        val centerY = item.root.top + (upY - downY) + item.root.height / 2f
        resetItem(item)

        val newCol = ((centerX - padSide) / cellW.coerceAtLeast(1f)).toInt().coerceIn(0, cols - 1)
        val newRow = ((centerY - padTop) / cellH.coerceAtLeast(1f)).toInt().coerceIn(0, rows - 1)
        val occ = items.firstOrNull { it !== item && it.col == newCol && it.row == newRow }
        if (occ != null) {
            val oldCol = item.col; val oldRow = item.row
            occ.col = oldCol; occ.row = oldRow
            savePos(occ.app.packageName, oldCol, oldRow)
        }
        item.col = newCol; item.row = newRow
        savePos(item.app.packageName, newCol, newRow)
        saveAllPinned()
        requestLayout()
        item.root.post { bounceItem(item) }
        onHaptic?.invoke(16L)
    }

    private fun bounceItem(item: CanvasItem) {
        item.root.animate().cancel()
        item.root.scaleX = 0.94f; item.root.scaleY = 0.94f
        item.root.animate()
            .scaleX(1.03f).scaleY(1.03f)
            .setDuration(90L).setInterpolator(softSpring)
            .withEndAction {
                item.root.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(150L).setInterpolator(softSpring).start()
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
        prefs.edit().putString("pos_p${currentPage}_$pkg", "$col,$row").apply()
    }

    private fun loadPos(pkg: String): Pair<Int, Int>? {
        val raw = prefs.getString("pos_p${currentPage}_$pkg", null) ?: return null
        val p = raw.split(",")
        if (p.size != 2) return null
        return (p[0].toIntOrNull() ?: return null) to (p[1].toIntOrNull() ?: return null)
    }

    private fun saveAllPinned() {
        prefs.edit()
            .putString("pinned_order_p$currentPage", items.map { it.app.packageName }.joinToString("|"))
            .apply()
    }
}

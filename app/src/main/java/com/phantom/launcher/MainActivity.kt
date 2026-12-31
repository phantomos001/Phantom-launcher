package com.phantom.launcher

import android.content.*
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.GridLayoutManager
import com.phantom.launcher.databinding.ActivityMainBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private lateinit var appAdapter: AppAdapter
    private lateinit var homeCanvas: HomeCanvasView
    private val handler = Handler(Looper.getMainLooper())
    private var allApps: List<AppInfo> = emptyList()
    private var isDrawerOpen = false
    private var startX = 0f
    private var startY = 0f
    private var downTime = 0L
    private var swipeMode = 0
    private var drawerDragActive = false
    private var dropHandled = false
    private var batteryPct = 85
    private var browserPkg: String? = null
    private var contextMenuView: FrameLayout? = null
    private var homeBlurred = false
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var currentPage = 0
    private lateinit var searchBar: TextView
    private lateinit var pageDots: TextView

    private val iosEase = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val softSpring = PathInterpolator(0.34f, 1.56f, 0.64f, 1f)
    private val smooth = DecelerateInterpolator(1.8f)
    private val bouncy = OvershootInterpolator(1.3f)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val sc = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (lvl >= 0 && sc > 0) batteryPct = lvl * 100 / sc
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            val now = Date()
            val pattern = when {
                WidgetPrefs.use24Hour && WidgetPrefs.showSeconds -> "HH:mm:ss"
                WidgetPrefs.use24Hour -> "HH:mm"
                WidgetPrefs.showSeconds -> "h:mm:ss a"
                else -> "h:mm a"
            }
            b.tvTime.text = SimpleDateFormat(pattern, Locale.getDefault()).format(now)
            b.tvTime.textSize = WidgetPrefs.clockSize
            b.tvTime.setTextColor(WidgetPrefs.clockColor)
            b.tvDate.text = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now)
            b.tvDate.visibility = if (WidgetPrefs.showDate) View.VISIBLE else View.GONE
            b.tvWeather.text = "🔋 $batteryPct% • ColorOS Smooth"
            b.tvWeather.visibility = if (WidgetPrefs.showBattery) View.VISIBLE else View.GONE
            b.clockCard.visibility = if (WidgetPrefs.showClock) View.VISIBLE else View.GONE
            if (::searchBar.isInitialized)
                searchBar.visibility = if (WidgetPrefs.showSearch) View.VISIBLE else View.GONE
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        WidgetPrefs.load(this)
        WidgetPrefs.currentPage = 0
        b.rvApps.clipChildren = true; b.rvApps.clipToPadding = true
        b.rvApps.overScrollMode = View.OVER_SCROLL_NEVER
        setupWidgets(); setupHomeCanvas(); setupDrawer(); setupHomeDragReceiver()
        setupDock(); loadApps(); animateEntrance()
        handler.post(ticker)
        b.clockCard.setOnLongClickListener {
            haptic(18L)
            WidgetEditor.showClock(this) { applyWidgets(); updatePageDots() }
            true
        }
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    private fun applyWidgets() {
        b.clockCard.visibility = if (WidgetPrefs.showClock) View.VISIBLE else View.GONE
        if (::searchBar.isInitialized)
            searchBar.visibility = if (WidgetPrefs.showSearch) View.VISIBLE else View.GONE
    }
    
    private fun setupWidgets() {
        searchBar = TextView(this).apply {
            id = View.generateViewId()
            text = "  🔍  Apps search karo"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(dp(18), dp(13), dp(18), dp(13))
            background = GradientDrawable().apply {
                cornerRadius = dp(30).toFloat()
                setColor(0xE6FFFFFF.toInt())
            }
            setOnClickListener { haptic(10L); openDrawer() }
            setOnLongClickListener {
                haptic(18L)
                WidgetEditor.showSearch(this@MainActivity) { applyWidgets() }
                true
            }
        }
        val slp = ConstraintLayout.LayoutParams(0, ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
            topToBottom = R.id.clockCard
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            topMargin = dp(10); marginStart = dp(20); marginEnd = dp(20)
        }
        b.homeContainer.addView(searchBar, slp)

        pageDots = TextView(this).apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(20), dp(6), dp(20), dp(6))
            setOnLongClickListener {
                haptic(18L)
                WidgetEditor.showPages(this@MainActivity) { updatePageDots() }
                true
            }
        }
        val dlp = ConstraintLayout.LayoutParams(0, ConstraintLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomToTop = R.id.tvHomeHint
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            bottomMargin = dp(2)
        }
        b.homeContainer.addView(pageDots, dlp)
        updatePageDots()
        applyWidgets()
    }

    private fun updatePageDots() {
        if (!::pageDots.isInitialized) return
        if (currentPage >= WidgetPrefs.pageCount) {
            currentPage = WidgetPrefs.pageCount - 1
            WidgetPrefs.currentPage = currentPage
            if (::homeCanvas.isInitialized) homeCanvas.setPage(currentPage)
            applyWidgets()
        }
        pageDots.text = (0 until WidgetPrefs.pageCount)
            .joinToString("  ") { if (it == currentPage) "●" else "○" }
        pageDots.visibility = if (WidgetPrefs.pageCount > 1) View.VISIBLE else View.GONE
    }
    
    private var pageAnimating = false

    private fun changePage(dir: Int) {
        if (pageAnimating) return
        val next = (currentPage + dir).coerceIn(0, WidgetPrefs.pageCount - 1)
        if (next == currentPage) return
        pageAnimating = true
        haptic(10L)

        val content = findViewById<ViewGroup>(android.R.id.content)
        val page = content.getChildAt(0)

        val bmp = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        page.draw(Canvas(bmp))
        val snap = ImageView(this).apply {
            setImageBitmap(bmp)
            layoutParams = ViewGroup.LayoutParams(page.width, page.height)
            cameraDistance = 9000f * resources.displayMetrics.density
        }
        content.addView(snap)

        currentPage = next
        WidgetPrefs.currentPage = currentPage
        WidgetPrefs.save(this)
        homeCanvas.setPage(currentPage)
        applyWidgets()
        updatePageDots()

        val w = page.width.toFloat()
        page.cameraDistance = 9000f * resources.displayMetrics.density
        page.rotationY = dir * 25f
        page.translationX = dir * w
        page.alpha = 1f

        snap.animate()
            .rotationY(-dir * 25f)
            .translationX(-dir * w)
            .alpha(1f)
            .setDuration(380)
            .setInterpolator(DecelerateInterpolator())
            .start()

        page.animate()
            .rotationY(0f)
            .translationX(0f)
            .alpha(1f)
            .setDuration(380)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                content.removeView(snap)
                bmp.recycle()
                page.rotationY = 0f
                page.translationX = 0f
                page.alpha = 1f
                pageAnimating = false
            }
            .start()
    }

    private fun setHomeBlur(blur: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (blur == homeBlurred) return
        homeBlurred = blur
        try {
            if (blur) {
                b.homeContainer.setRenderEffect(
                    RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP)
                )
                window.setBackgroundBlurRadius(100)
            } else {
                b.homeContainer.setRenderEffect(null)
                window.setBackgroundBlurRadius(0)
            }
        } catch (_: Exception) {}
    }

    private fun setupHomeCanvas() {
        b.rvHomeApps.visibility = View.GONE
        homeCanvas = HomeCanvasView(this)
        val lp = ConstraintLayout.LayoutParams(0, 0).apply {
            topToBottom = searchBar.id; bottomToTop = pageDots.id
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            topMargin = dp(6); bottomMargin = dp(4)
        }
        b.homeContainer.addView(homeCanvas, lp)
        homeCanvas.onOpenApp = { app -> haptic(12L); launchPkg(app.packageName) }
        homeCanvas.onHaptic = { ms -> haptic(ms) }
        homeCanvas.onRequestContextMenu = { app -> showAppContextMenu(app) }
        homeCanvas.onDismissContextMenu = { dismissAppContextMenu() }
    }
    
    private fun setupHomeDragReceiver() {
        b.homeContainer.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> { b.tvHomeHint.text = "Drop anywhere on Home"; true }
                DragEvent.ACTION_DROP -> {
                    val app = event.localState as? AppInfo
                    if (app != null) {
                        val cL = IntArray(2); val hL = IntArray(2)
                        homeCanvas.getLocationInWindow(cL); b.homeContainer.getLocationInWindow(hL)
                        homeCanvas.dropFromDrawer(app, event.x - (cL[0] - hL[0]), event.y - (cL[1] - hL[1]))
                        dropHandled = true
                        Toast.makeText(this, "${app.label} placed on Home", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    if (drawerDragActive) {
                        drawerDragActive = false
                        b.tvHomeHint.text = "Swipe up to open apps"
                        b.drawerContainer.animate().cancel()
                        b.drawerContainer.animate().translationY(0f).setDuration(240L).setInterpolator(iosEase).start()
                        if (dropHandled) { dropHandled = false; closeDrawer() }
                    }
                    true
                }
                else -> true
            }
        }
    }

    private fun animateEntrance() {
        b.clockCard.alpha = 0f; b.clockCard.scaleX = 0.94f; b.clockCard.scaleY = 0.94f; b.clockCard.translationY = -16f
        b.clockCard.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(420L).setInterpolator(iosEase).start()
        b.llDock.alpha = 0f; b.llDock.translationY = 30f
        b.llDock.animate().alpha(1f).translationY(0f).setStartDelay(80L).setDuration(380L).setInterpolator(iosEase).start()
        for (i in 0 until b.llDock.childCount) {
            val c = b.llDock.getChildAt(i)
            c.alpha = 0f; c.scaleX = 0.9f; c.scaleY = 0.9f; c.translationY = 14f
            c.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setStartDelay(140L + i * 28L).setDuration(320L).setInterpolator(softSpring).start()
        }
        b.tvHomeHint.alpha = 0f
        b.tvHomeHint.animate().alpha(0.8f).setStartDelay(520L).setDuration(400L).setInterpolator(iosEase).start()
    }

    private fun drawerHeight(): Float =
        if (b.drawerContainer.height > 0) b.drawerContainer.height.toFloat()
        else resources.displayMetrics.heightPixels.toFloat()

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        dismissAppContextMenu()
        if (isDrawerOpen) snapDrawerClosed()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            if (drawerDragActive) {
                drawerDragActive = false
                b.drawerContainer.animate().cancel()
                b.drawerContainer.animate().translationY(0f).setDuration(180L).start()
            }
            if (::homeCanvas.isInitialized && homeCanvas.isCurrentlyDragging()) {
                homeCanvas.cancelTouch()
            }
        }
        if (drawerDragActive) return super.dispatchTouchEvent(ev)
        if (::homeCanvas.isInitialized && homeCanvas.isCurrentlyDragging()) {
            return super.dispatchTouchEvent(ev)
        }
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x; startY = ev.y
                downTime = SystemClock.uptimeMillis(); swipeMode = 0
            }
            MotionEvent.ACTION_MOVE -> {
                if (::homeCanvas.isInitialized && homeCanvas.isPressing()) {
                    val dist = hypot((ev.x - startX).toDouble(), (ev.y - startY).toDouble())
                    if (dist > dp(24).toFloat()) {
                        homeCanvas.cancelTouch()
                    } else {
                        return super.dispatchTouchEvent(ev)
                    }
                }
                val dx = ev.x - startX; val dy = ev.y - startY
                if (swipeMode == 0) {
                    if (!isDrawerOpen && dy < -20f && abs(dy) > abs(dx) * 1.1f) {
                        dismissAppContextMenu()
                        swipeMode = 1; beginDrawerSwipeOpen()
                    } else if (isDrawerOpen && dy > 20f && abs(dy) > abs(dx) * 1.1f && !b.rvApps.canScrollVertically(-1)) {
                        swipeMode = 2
                        b.drawerContainer.animate().cancel(); b.homeContainer.animate().cancel(); haptic(8L)
                    }
                }
                if (swipeMode == 1) { updateDrawerOpenSwipe(dy); return true }
                else if (swipeMode == 2) { updateDrawerCloseSwipe(dy); return true }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (swipeMode == 1) {
                    val dy = ev.y - startY
                    val dt = (SystemClock.uptimeMillis() - downTime).coerceAtLeast(1L)
                    val vel = (-dy) / (dt / 1000f)
                    val th = resources.displayMetrics.heightPixels.toFloat() * 0.12f
                    if (ev.action == MotionEvent.ACTION_UP && (-dy > th || vel > 750f)) snapDrawerOpen()
                    else snapDrawerBackToHome()
                    swipeMode = 0; return true
                } else if (swipeMode == 2) {
                    val dy = ev.y - startY
                    val dt = (SystemClock.uptimeMillis() - downTime).coerceAtLeast(1L)
                    val vel = dy / (dt / 1000f)
                    val th = resources.displayMetrics.heightPixels.toFloat() * 0.08f
                    if (ev.action == MotionEvent.ACTION_UP && (dy > th || vel > 700f)) snapDrawerClosed()
                    else snapDrawerOpen()
                    swipeMode = 0; return true
                }
                if (ev.action == MotionEvent.ACTION_UP && !isDrawerOpen && contextMenuView == null) {
                    val mdx = ev.x - startX; val mdy = ev.y - startY
                    if (abs(mdx) > dp(70) && abs(mdx) > abs(mdy) * 1.5f &&
                        !(::homeCanvas.isInitialized && homeCanvas.isPressing())) {
                        changePage(if (mdx < 0) 1 else -1)
                        return true
                    }
                    val tapDt = SystemClock.uptimeMillis() - downTime
                    if (abs(mdx) < dp(24) && abs(mdy) < dp(24) && tapDt < 250L &&
                        !(::homeCanvas.isInitialized && homeCanvas.isPressing())) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastTapTime < 350L &&
                            abs(ev.x - lastTapX) < dp(60) && abs(ev.y - lastTapY) < dp(60)) {
                            lastTapTime = 0L
                            lockPhone()
                            return true
                        }
                        lastTapTime = now; lastTapX = ev.x; lastTapY = ev.y
                    }
                }
                val dx = ev.x - startX; val dy = ev.y - startY
                val dt = (SystemClock.uptimeMillis() - downTime).coerceAtLeast(1L)
                val vY = dy / (dt / 1000f)
                if (abs(dy) > abs(dx) && (abs(dy) > 70f || abs(vY) > 800f)) {
                    if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
                    if (!isDrawerOpen && dy < 0f) { openDrawer(); return true }
                    if (isDrawerOpen && dy > 0f && !b.rvApps.canScrollVertically(-1)) { closeDrawer(); return true }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }
    
    private fun beginDrawerSwipeOpen() {
        dismissAppContextMenu()
        if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
        hideKeyboard(); b.etSearch.clearFocus(); b.rvApps.scrollToPosition(0)
        b.drawerContainer.animate().cancel(); b.homeContainer.animate().cancel()
        b.drawerContainer.visibility = View.VISIBLE
        b.drawerContainer.alpha = 1f
        b.drawerContainer.translationY = drawerHeight()
        b.drawerContainer.scaleX = 1f; b.drawerContainer.scaleY = 1f
        b.rvApps.alpha = 0.3f; b.rvApps.translationY = dp(24).toFloat(); b.rvApps.scaleX = 0.97f; b.rvApps.scaleY = 0.97f
        appAdapter.updateList(currentDrawerList(), withEntrance = false)
        haptic(8L)
    }

    private fun updateDrawerOpenSwipe(dy: Float) {
        val maxD = resources.displayMetrics.heightPixels.toFloat() * 0.52f
        val p = (-dy / maxD).coerceIn(0f, 0.90f)
        b.drawerContainer.translationY = (1f - p) * drawerHeight()
        val hs = 1f - 0.08f * p
        b.homeContainer.scaleX = hs; b.homeContainer.scaleY = hs
        b.homeContainer.alpha = 1f - 0.52f * p
        b.homeContainer.translationY = -dp(12) * p
        b.rvApps.alpha = 0.3f + 0.7f * p
        b.rvApps.translationY = dp(24).toFloat() * (1f - p)
        val rs = 0.97f + 0.03f * p
        b.rvApps.scaleX = rs; b.rvApps.scaleY = rs
    }

    private fun updateDrawerCloseSwipe(dy: Float) {
        val maxD = resources.displayMetrics.heightPixels.toFloat() * 0.42f
        val p = (dy / maxD).coerceIn(0f, 0.90f)
        b.drawerContainer.translationY = p * drawerHeight()
        val hs = 0.92f + 0.08f * p
        b.homeContainer.scaleX = hs; b.homeContainer.scaleY = hs
        b.homeContainer.alpha = 0.48f + 0.52f * p
        b.homeContainer.translationY = -dp(12) + dp(12) * p
        b.rvApps.alpha = 1f - 0.5f * p
        b.rvApps.translationY = dp(20).toFloat() * p
    }

    private fun snapDrawerOpen() {
        val wasClosed = !isDrawerOpen; isDrawerOpen = true
        b.drawerContainer.animate().cancel(); b.homeContainer.animate().cancel()
        b.drawerContainer.visibility = View.VISIBLE; b.drawerContainer.alpha = 1f
        b.drawerContainer.animate().translationY(0f).setDuration(260L).setInterpolator(iosEase).start()
        b.homeContainer.animate().scaleX(0.92f).scaleY(0.92f).alpha(0.55f).translationY(-dp(12).toFloat()).setDuration(260L).setInterpolator(iosEase).start()
        b.rvApps.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(240L).setInterpolator(iosEase).start()
        setHomeBlur(true)
        if (wasClosed) haptic(12L)
    }

    private fun snapDrawerBackToHome() {
        b.drawerContainer.animate().cancel(); b.homeContainer.animate().cancel()
        b.drawerContainer.animate().translationY(drawerHeight()).setDuration(220L).setInterpolator(iosEase)
            .withEndAction { if (!isDrawerOpen) { b.drawerContainer.visibility = View.GONE; setHomeBlur(false) } }.start()
        b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f).setDuration(220L).setInterpolator(iosEase).start()
        haptic(6L)
    }

    private fun snapDrawerClosed() {
        isDrawerOpen = false; hideKeyboard(); b.etSearch.clearFocus()
        b.drawerContainer.animate().cancel(); b.homeContainer.animate().cancel()
        b.drawerContainer.animate().translationY(drawerHeight()).setDuration(230L).setInterpolator(iosEase)
            .withEndAction {
                b.drawerContainer.visibility = View.GONE
                b.drawerContainer.translationY = 0f
                b.etSearch.setText("")
                setHomeBlur(false)
            }.start()
        b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f).setDuration(240L).setInterpolator(iosEase).start()
        haptic(8L)
    }

    private fun setupDrawer() {
        appAdapter = AppAdapter(emptyList(), { app -> haptic(12L); launchPkg(app.packageName) }, { app, v -> startDrawerDrag(app, v) })
        b.rvApps.layoutManager = GridLayoutManager(this, 4)
        b.rvApps.adapter = appAdapter
        b.rvApps.itemAnimator?.addDuration = 140L
        b.rvApps.itemAnimator?.moveDuration = 140L
        b.etSearch.setOnDragListener { _, _ -> true }
        b.btnCloseDrawer.setOnClickListener { haptic(10L); closeDrawer() }
        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) { filterApps(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun startDrawerDrag(app: AppInfo, view: View) {
        haptic(18L); hideKeyboard(); b.etSearch.clearFocus()
        drawerDragActive = true; dropHandled = false
        b.drawerContainer.animate().cancel()
        b.drawerContainer.animate().translationY(b.drawerContainer.height.toFloat() * 1.05f).alpha(0.15f)
            .setDuration(220L).setInterpolator(iosEase).start()
        val data = ClipData.newIntent("phantom_pin", Intent())
        val shadow = View.DragShadowBuilder(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) view.startDragAndDrop(data, shadow, app, 0)
        else { @Suppress("DEPRECATION") view.startDrag(data, shadow, app, 0) }
    }

    private fun openDrawer() {
        if (isDrawerOpen) return
        dismissAppContextMenu()
        if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
        hideKeyboard(); b.etSearch.clearFocus(); b.rvApps.scrollToPosition(0)
        b.drawerContainer.animate().cancel(); b.drawerContainer.visibility = View.VISIBLE
        b.drawerContainer.alpha = 1f
        b.drawerContainer.translationY = drawerHeight() * 0.42f
        b.rvApps.alpha = 0f; b.rvApps.translationY = dp(20).toFloat(); b.rvApps.scaleX = 0.96f; b.rvApps.scaleY = 0.96f
        appAdapter.updateList(currentDrawerList(), withEntrance = false)
        snapDrawerOpen()
    }

    private fun closeDrawer() { if (isDrawerOpen) snapDrawerClosed() }

    private fun currentDrawerList(): List<AppInfo> {
        val q = b.etSearch.text?.toString()?.trim()?.lowercase().orEmpty()
        return if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) }
    }
    
    private fun setDockIcon(iv: ImageView, drawable: Drawable) {
        iv.setImageDrawable(drawable)
        val adaptive = drawable is AdaptiveIconDrawable
        iv.scaleX = if (adaptive) 1.15f else 1f
        iv.scaleY = if (adaptive) 1.15f else 1f
    }

    private fun resolveBrowser(): Drawable {
        val known = listOf("com.heytap.browser", "com.android.chrome", "com.microsoft.emmx", "org.mozilla.firefox", "com.brave.browser", "com.opera.browser", "com.kiwibrowser.browser", "com.sec.android.app.sbrowser")
        for (pkg in known) {
            try {
                val li = packageManager.getLaunchIntentForPackage(pkg)
                if (li != null) { browserPkg = pkg; return packageManager.getActivityIcon(li) }
                val d = packageManager.getApplicationIcon(pkg)
                browserPkg = pkg; return d
            } catch (_: Exception) {}
        }
        try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
            val ri = packageManager.resolveActivity(i, 0)
            if (ri != null && ri.activityInfo.packageName != "android") {
                browserPkg = ri.activityInfo.packageName
                return ri.loadIcon(packageManager)
            }
        } catch (_: Exception) {}
        return packageManager.defaultActivityIcon
    }

    private fun resolveIntentIcon(intent: Intent): Drawable {
        return try {
            val ri = packageManager.resolveActivity(intent, 0)
            if (ri != null) ri.loadIcon(packageManager) else packageManager.defaultActivityIcon
        } catch (_: Exception) { packageManager.defaultActivityIcon }
    }

    private fun setupDock() {
        setDockIcon(b.dockPhone, resolveIntentIcon(Intent(Intent.ACTION_DIAL)))
        setDockIcon(b.dockMessages, resolveIntentIcon(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)))
        setDockIcon(b.dockBrowser, resolveBrowser())
        setDockIcon(b.dockCamera, resolveIntentIcon(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))
        b.dockDrawer.setImageResource(R.drawable.ic_drawer_grid)
        b.dockPhone.setOnClickListener { dockTap(it); openIntent(Intent(Intent.ACTION_DIAL), "Dialer not found") }
        b.dockMessages.setOnClickListener { dockTap(it); openIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING), "Messages not found") }
        b.dockBrowser.setOnClickListener { dockTap(it); openBrowser() }
        b.dockCamera.setOnClickListener { dockTap(it); openIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera not found") }
        b.dockDrawer.setOnClickListener { dockTap(it); openDrawer() }
    }

    private fun openBrowser() {
        val p = browserPkg
        if (p != null) {
            val li = packageManager.getLaunchIntentForPackage(p)
            if (li != null) try { startActivity(li); return } catch (_: Exception) {}
        }
        openIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")), "Browser not found")
    }

    private fun loadApps() {
        val pm = packageManager
        allApps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
            .sortedBy { it.label.lowercase() }
        appAdapter.updateList(allApps, withEntrance = false)
        homeCanvas.syncApps(allApps, allApps.take(8).map { it.packageName })
        b.tvAppCount.text = "${allApps.size} Apps installed"
    }

    private fun filterApps(q: String) {
        val s = q.trim().lowercase()
        val filtered = if (s.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(s) }
        appAdapter.updateList(filtered, withEntrance = false)
        b.tvAppCount.text = if (s.isEmpty()) "${allApps.size} Apps installed" else "${filtered.size} results"
    }

    private fun launchPkg(pkg: String) {
        dismissAppContextMenu()
        if (isDrawerOpen) {
            isDrawerOpen = false; b.drawerContainer.animate().cancel()
            b.drawerContainer.visibility = View.GONE
            b.drawerContainer.translationY = 0f
            b.homeContainer.animate().cancel()
            b.homeContainer.scaleX = 1f; b.homeContainer.scaleY = 1f
            b.homeContainer.alpha = 1f; b.homeContainer.translationY = 0f
            b.etSearch.setText("")
            setHomeBlur(false)
        }
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) try { startActivity(i) } catch (_: Exception) { Toast.makeText(this, "Unable to open", Toast.LENGTH_SHORT).show() }
        else Toast.makeText(this, "App not found", Toast.LENGTH_SHORT).show()
    }

    private fun openIntent(i: Intent, msg: String) {
        try { startActivity(i) } catch (_: Exception) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun dockTap(v: View) {
        v.animate().cancel()
        v.animate().scaleX(0.88f).scaleY(0.88f).translationY(4f).setDuration(80L).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(220L).setInterpolator(softSpring).start()
        }.start()
        haptic(10L)
    }

    private fun lockPhone() {
        try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            val admin = ComponentName(this, PhantomDeviceAdminReceiver::class.java)
            if (dpm.isAdminActive(admin)) {
                haptic(20L)
                dpm.lockNow()
            } else {
                Toast.makeText(this, "Double tap lock ke liye permission do", Toast.LENGTH_LONG).show()
                startActivity(Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                    putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Phantom me double tap se screen lock karne ke liye")
                })
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Lock nahi ho paya", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppContextMenu(app: AppInfo) {
        dismissAppContextMenu()
        haptic(18L)
        val dim = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(90, 0, 0, 0))
            alpha = 0f
            setOnClickListener { dismissAppContextMenu() }
        }
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.argb(235, 38, 38, 44))
            }
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dp(16).toFloat()
            alpha = 0f; scaleX = 0.92f; scaleY = 0.92f
        }
        fun menuRow(icon: String, label: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(16), dp(12))
                background = GradientDrawable().apply { cornerRadius = dp(14).toFloat() }
                isClickable = true; isFocusable = true
            }
            val tvIcon = TextView(this).apply {
                text = icon; textSize = 17f; setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(dp(34), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val tvLabel = TextView(this).apply {
                text = label; textSize = 16f; setTextColor(Color.WHITE)
            }
            row.addView(tvIcon); row.addView(tvLabel)
            row.setOnClickListener { haptic(12L); dismissAppContextMenu(); action() }
            menu.addView(row, LinearLayout.LayoutParams(dp(240), LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        menuRow("ℹ️", "App Info") {
            openIntent(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), "Unable to open")
        }
        menuRow("🗑️", "Remove from Home") {
            homeCanvas.removeApp(app.packageName)
            Toast.makeText(this, "${app.label} removed from Home", Toast.LENGTH_SHORT).show()
        }
        menuRow("❌", "Uninstall") {
            openIntent(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")), "Unable to uninstall")
        }
        dim.addView(menu, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        b.root.addView(dim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        contextMenuView = dim
        dim.animate().alpha(1f).setDuration(160L).setInterpolator(iosEase).start()
        menu.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220L).setInterpolator(softSpring).start()
    }

    private fun dismissAppContextMenu() {
        val menu = contextMenuView ?: return
        contextMenuView = null
        if (::homeCanvas.isInitialized) homeCanvas.clearPress()
        menu.animate().cancel()
        menu.animate().alpha(0f).setDuration(140L).setInterpolator(iosEase)
            .withEndAction { try { b.root.removeView(menu) } catch (_: Exception) {} }.start()
    }

    private fun hideKeyboard() {
        try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(b.root.windowToken, 0)
        } catch (_: Exception) {}
    }

    private fun haptic(ms: Long) {
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            else { @Suppress("DEPRECATION") v.vibrate(ms) }
        } catch (_: Exception) {}
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (contextMenuView != null) dismissAppContextMenu()
        else if (isDrawerOpen) closeDrawer()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(ticker)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }
}

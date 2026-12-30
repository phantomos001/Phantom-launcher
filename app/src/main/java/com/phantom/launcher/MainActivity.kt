package com.phantom.launcher

import android.content.*
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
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
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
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

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private lateinit var appAdapter: AppAdapter
    private lateinit var homeCanvas: HomeCanvasView
    private val handler = Handler(Looper.getMainLooper())
    private var allApps: List<AppInfo> = emptyList()
    private var isDrawerOpen = false
    private var isQsOpen = false
    private var isTorchOn = false
    private var autoRotateOn = true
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
            b.tvTime.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val d = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now)
            b.tvDate.text = d; b.tvQsDate.text = d
            b.tvWeather.text = "🔋 $batteryPct% • ColorOS Smooth"
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.rvApps.clipChildren = true; b.rvApps.clipToPadding = true
        b.rvApps.overScrollMode = View.OVER_SCROLL_NEVER
        setupHomeCanvas(); setupDrawer(); setupHomeDragReceiver()
        setupDock(); setupQs(); loadApps(); animateEntrance()
        handler.post(ticker)
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    // 🌫️ ColorOS-style Wallpaper Blur behind Drawer/QS (Android 12+)
    private fun setHomeBlur(blur: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (blur == homeBlurred) return
        homeBlurred = blur
        try {
            if (blur) {
                b.homeContainer.setRenderEffect(
                    RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP)
                )
            } else {
                b.homeContainer.setRenderEffect(null)
            }
        } catch (_: Exception) {}
    }

    private fun setupHomeCanvas() {
        b.rvHomeApps.visibility = View.GONE
        homeCanvas = HomeCanvasView(this)
        val lp = ConstraintLayout.LayoutParams(0, 0).apply {
            topToBottom = R.id.clockCard; bottomToTop = R.id.tvHomeHint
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
                        b.tvHomeHint.text = "Swipe up for apps • Swipe down for controls"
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
        if (isQsOpen) closeQs()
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
                if (!isDrawerOpen && !isQsOpen && dy < -20f && abs(dy) > abs(dx) * 1.1f) {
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
            val dx = ev.x - startX; val dy = ev.y - startY
            val dt = (SystemClock.uptimeMillis() - downTime).coerceAtLeast(1L)
            val vY = dy / (dt / 1000f)
            if (abs(dy) > abs(dx) && (abs(dy) > 70f || abs(vY) > 800f)) {
                if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
                if (!isQsOpen && !isDrawerOpen && dy > 0f) { openQs(); return true }
                if (isQsOpen && dy < 0f) { closeQs(); return true }
                if (!isDrawerOpen && !isQsOpen && dy < 0f) { openDrawer(); return true }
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

private fun setupQs() {
    b.btnCloseQs.setOnClickListener { closeQs() }
    b.btnCloseQsBottom.setOnClickListener { closeQs() }
    b.btnQsSettings.setOnClickListener { bounce(it); openIntent(Intent(Settings.ACTION_SETTINGS), "Settings unavailable") }
    b.tileWifiBig.setOnClickListener {
        bounce(it)
        openIntent(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi unavailable")
    }
    b.tileBluetooth.setOnClickListener { bounce(it); openIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth unavailable") }
    b.tileFlashlight.setOnClickListener { bounce(it); toggleTorch() }
    b.tileAirplane.setOnClickListener { bounce(it); openIntent(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), "Airplane unavailable") }
    b.tileRotate.setOnClickListener {
        bounce(it); autoRotateOn = !autoRotateOn
        b.tileRotate.setBackgroundResource(if (autoRotateOn) R.drawable.bg_bento_tile_active else R.drawable.bg_bento_tile)
    }
    b.tileSound.setOnClickListener { bounce(it); openIntent(Intent(Settings.ACTION_SOUND_SETTINGS), "Sound unavailable") }
    b.seekBrightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
            if (fromUser) { window.attributes = window.attributes.apply { screenBrightness = (p / 100f).coerceIn(0.02f, 1f) } }
        }
        override fun onStartTrackingTouch(sb: SeekBar?) {}
        override fun onStopTrackingTouch(sb: SeekBar?) { haptic(8L) }
    })
    b.btnNotifAccess.setOnClickListener { bounce(it); openIntent(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Notification access unavailable") }
    b.btnSystemShade.setOnClickListener { bounce(it); expandShade() }
}

private fun openQs() {
    if (isQsOpen) return
    dismissAppContextMenu()
    if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
    isQsOpen = true; fillNotifications()
    setHomeBlur(true)
    val h = resources.displayMetrics.heightPixels.toFloat()
    b.qsContainer.animate().cancel(); b.qsContainer.visibility = View.VISIBLE
    b.qsContainer.alpha = 1f; b.qsContainer.translationY = -h
    b.qsContainer.animate().translationY(0f).setDuration(340L).setInterpolator(iosEase).start()
    b.homeContainer.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.55f).setDuration(300L).setInterpolator(iosEase).start()
    val tiles = listOf<View>(b.tileWifiBig, b.tileBluetooth, b.tileFlashlight, b.tileAirplane, b.tileRotate, b.tileSound)
    tiles.forEachIndexed { i, v ->
        v.animate().cancel()
        v.alpha = 0f; v.translationY = 14f; v.scaleX = 0.97f; v.scaleY = 0.97f
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setStartDelay(80L + i * 22L).setDuration(260L).setInterpolator(iosEase).start()
    }
    haptic(14L)
}

private fun closeQs() {
    if (!isQsOpen) return
    isQsOpen = false; val h = resources.displayMetrics.heightPixels.toFloat()
    listOf<View>(b.tileWifiBig, b.tileBluetooth, b.tileFlashlight, b.tileAirplane, b.tileRotate, b.tileSound).forEach {
        it.animate().cancel(); it.alpha = 1f; it.translationY = 0f; it.scaleX = 1f; it.scaleY = 1f
    }
    b.qsContainer.animate().cancel()
    b.qsContainer.animate().translationY(-h).setDuration(250L).setInterpolator(iosEase)
        .withEndAction {
            b.qsContainer.visibility = View.GONE
            if (!isDrawerOpen) setHomeBlur(false)
        }.start()
    b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260L).setInterpolator(iosEase).start()
    haptic(8L)
}

private fun fillNotifications() {
    b.llNotifications.removeAllViews()
    val listener = PhantomNotificationListener.instance
    var count = 0
    if (listener != null) try {
        listener.activeNotifications?.take(6)?.forEach { sbn ->
            val ex = sbn.notification.extras
            addNotifCard(ex.getCharSequence("android.title")?.toString() ?: "Notification",
                ex.getCharSequence("android.text")?.toString() ?: sbn.packageName)
            count++
        }
    } catch (_: Exception) {}
    if (count == 0) {
        addNotifCard("Phantom Control Center", "Pull down anytime for Realme-style quick toggles & brightness.")
        addNotifCard("Battery & System", "ColorOS smooth mode active • $batteryPct% remaining")
        addNotifCard("Tip: Hold 0.8s on Home icon", "Menu ya drag & drop ke liye 0.8 second hold karo.")
    }
}

private fun addNotifCard(title: String, body: String) {
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(32, 24, 32, 24); background = getDrawable(R.drawable.bg_notif_card)
    }
    card.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 14f; setTypeface(typeface, android.graphics.Typeface.BOLD) })
    card.addView(TextView(this).apply { text = body; setTextColor(0xCCFFFFFF.toInt()); textSize = 12f; setPadding(0, 6, 0, 0) })
    card.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 18 }
    b.llNotifications.addView(card)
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

    private fun bounce(v: View) {
        v.animate().cancel()
        v.animate().scaleX(0.90f).scaleY(0.90f).setDuration(80L).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(210L).setInterpolator(softSpring).start()
        }.start()
        haptic(10L)
    }

    private fun toggleTorch() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: return
            isTorchOn = !isTorchOn; cm.setTorchMode(id, isTorchOn)
            b.tileFlashlight.setBackgroundResource(if (isTorchOn) R.drawable.bg_bento_tile_active else R.drawable.bg_bento_tile)
        } catch (_: Exception) { Toast.makeText(this, "Flashlight unavailable", Toast.LENGTH_SHORT).show() }
    }

    private fun expandShade() {
        try {
            val s = getSystemService(Context.STATUS_BAR_SERVICE)
            s.javaClass.getMethod("expandNotificationsPanel").invoke(s)
            closeQs()
        } catch (_: Exception) { Toast.makeText(this, "Pull down from status bar", Toast.LENGTH_SHORT).show() }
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

    private fun showAppContextMenu(app: AppInfo) {
        dismissAppContextMenu()
        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(0x77000000)
            isClickable = true
            setOnClickListener {
                homeCanvas.dismissContextMenuState()
                dismissAppContextMenu()
            }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(0xF213131C.toInt())
                setStroke(dp(1), 0x44FFFFFF)
            }
            elevation = dp(18).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val iconIv = ImageView(this).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        }
        val nameTv = TextView(this).apply {
            text = app.label
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(14), 0, 0, 0)
        }
        header.addView(iconIv)
        header.addView(nameTv)
        card.addView(header)

        card.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(12))
        })

        fun addOption(label: String, emoji: String, color: Int, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(14), dp(12), dp(14))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(0x1FFFFFFF)
                }
                isClickable = true
                setOnClickListener {
                    haptic(14L)
                    onClick()
                }
            }
            row.addView(TextView(this).apply { text = emoji; textSize = 18f })
            row.addView(TextView(this).apply {
                text = "   $label"
                setTextColor(color)
                textSize = 14.5f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            row.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            card.addView(row)
        }

        addOption("Open App", "📱", Color.WHITE) {
            homeCanvas.dismissContextMenuState()
            dismissAppContextMenu()
            launchPkg(app.packageName)
        }
        addOption("App Info", "ℹ️", Color.WHITE) {
            homeCanvas.dismissContextMenuState()
            dismissAppContextMenu()
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")))
            } catch (_: Exception) {
                Toast.makeText(this, "App info unavailable", Toast.LENGTH_SHORT).show()
            }
        }
        addOption("Remove from Home Screen", "🗑️", 0xFFFF6B6B.toInt()) {
            homeCanvas.dismissContextMenuState()
            dismissAppContextMenu()
            homeCanvas.removeAppFromHome(app.packageName)
            Toast.makeText(this, "${app.label} removed from Home", Toast.LENGTH_SHORT).show()
        }

        card.addView(TextView(this).apply {
            text = "Hold & drag icon to move position"
            setTextColor(0x88FFFFFF.toInt())
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(2))
        })

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dp(16); rightMargin = dp(16); bottomMargin = dp(34)
        }
        overlay.addView(card, lp)

        b.root.addView(overlay)
        contextMenuView = overlay

        card.alpha = 0f; card.translationY = 120f; card.scaleX = 0.92f; card.scaleY = 0.92f
        card.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(260L).setInterpolator(iosEase).start()
    }

    private fun dismissAppContextMenu() {
        val v = contextMenuView ?: return
        contextMenuView = null
        v.animate().alpha(0f).setDuration(160L).withEndAction {
            try { b.root.removeView(v) } catch (_: Exception) {}
        }.start()
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(b.root.windowToken, 0)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun haptic(ms: Long) {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else { @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) vib.vibrate(VibrationEffect.createOneShot(ms, 120))
        else { @Suppress("DEPRECATION") vib.vibrate(ms) }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(ticker)
        dismissAppContextMenu()
        setHomeBlur(false)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
        if (isTorchOn) try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.cameraIdList.firstOrNull()?.let { cm.setTorchMode(it, false) }
        } catch (_: Exception) {}
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (contextMenuView != null) {
            homeCanvas.dismissContextMenuState()
            dismissAppContextMenu()
        } else if (isQsOpen) closeQs()
        else if (isDrawerOpen) closeDrawer()
    }
}

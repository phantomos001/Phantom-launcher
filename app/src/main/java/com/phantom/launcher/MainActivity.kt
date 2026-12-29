package com.phantom.launcher

import android.content.*
import android.graphics.Color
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
    private var swipeDecided = false
    private var drawerDragActive = false
    private var dropHandled = false

    private val bouncy = OvershootInterpolator(2.2f)
    private val soft = OvershootInterpolator(1.35f)
    private val smooth = DecelerateInterpolator(1.8f)
    private val iosEase = PathInterpolator(0.18f, 1f, 0.32f, 1f)

    private val ticker = object : Runnable {
        override fun run() {
            val now = Date()
            val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val d = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now)
            b.tvTime.text = t; b.tvDate.text = d; b.tvQsDate.text = d
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.rvApps.clipChildren = true
        b.rvApps.clipToPadding = true
        b.rvApps.overScrollMode = View.OVER_SCROLL_NEVER

        setupHomeCanvas()
        setupDrawer()
        setupHomeDragReceiver()
        setupDock()
        setupQs()
        loadApps()
        animateEntrance()
        handler.post(ticker)
    }

    private fun setupHomeCanvas() {
        b.rvHomeApps.visibility = View.GONE
        homeCanvas = HomeCanvasView(this)
        val lp = ConstraintLayout.LayoutParams(0, 0).apply {
            topToBottom = R.id.clockCard; bottomToTop = R.id.tvHomeHint
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
            topMargin = dp(8); bottomMargin = dp(6)
        }
        b.homeContainer.addView(homeCanvas, lp)
        homeCanvas.onOpenApp = { app -> haptic(14L); launchPkg(app.packageName) }
        homeCanvas.onHaptic = { ms -> haptic(ms) }
    }

    private fun setupHomeDragReceiver() {
        b.homeContainer.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> { b.tvHomeHint.text = "Drop anywhere on Home grid"; true }
                DragEvent.ACTION_DROP -> {
                    val app = event.localState as? AppInfo
                    if (app != null) {
                        val cLoc = IntArray(2); val hLoc = IntArray(2)
                        homeCanvas.getLocationInWindow(cLoc); b.homeContainer.getLocationInWindow(hLoc)
                        homeCanvas.dropFromDrawer(app, event.x - (cLoc[0] - hLoc[0]), event.y - (cLoc[1] - hLoc[1]))
                        dropHandled = true
                        Toast.makeText(this, "${app.label} placed on Home", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    if (drawerDragActive) {
                        drawerDragActive = false
                        b.tvHomeHint.text = "Hold & drag app to Home • Swipe up: Drawer • Swipe down: Control Center"
                        b.drawerContainer.animate().translationY(0f).alpha(1f).setDuration(220L).start()
                        if (dropHandled) { dropHandled = false; closeDrawer() }
                    }
                    true
                }
                else -> true
            }
        }
    }

    private fun animateEntrance() {
        b.clockCard.alpha = 0f; b.clockCard.scaleX = 0.8f; b.clockCard.scaleY = 0.8f; b.clockCard.translationY = -30f
        b.clockCard.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(450L).setInterpolator(bouncy).start()
        b.llDock.alpha = 0f; b.llDock.translationY = 70f
        b.llDock.animate().alpha(1f).translationY(0f).setStartDelay(120L).setDuration(430L).setInterpolator(bouncy).start()
    }

    private fun drawerHeight(): Float =
        if (b.drawerContainer.height > 0) b.drawerContainer.height.toFloat()
        else resources.displayMetrics.heightPixels.toFloat()

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (drawerDragActive) return super.dispatchTouchEvent(ev)
        if (::homeCanvas.isInitialized && homeCanvas.isCurrentlyDragging()) return super.dispatchTouchEvent(ev)

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x; startY = ev.y
                downTime = SystemClock.uptimeMillis()
                swipeMode = 0; swipeDecided = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - startX; val dy = ev.y - startY
                if (!swipeDecided) {
                    if (!isDrawerOpen && !isQsOpen) {
                        if (dy < -24f && abs(dy) > abs(dx) * 1.15f) {
                            swipeDecided = true; swipeMode = 1; beginDrawerSwipeOpen()
                        }
                    } else if (isDrawerOpen) {
                        if (dy > 24f && abs(dy) > abs(dx) * 1.15f && !b.rvApps.canScrollVertically(-1)) {
                            swipeDecided = true; swipeMode = 2
                            b.drawerContainer.animate().cancel(); haptic(10L)
                        }
                    }
                }
                if (swipeMode == 1) { updateDrawerOpenSwipe(dy); return true }
                else if (swipeMode == 2) { updateDrawerCloseSwipe(dy); return true }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (swipeMode == 1) {
                    finishDrawerOpenSwipe(ev.y - startY, ev.action == MotionEvent.ACTION_UP)
                    swipeMode = 0; swipeDecided = false; return true
                } else if (swipeMode == 2) {
                    finishDrawerCloseSwipe(ev.y - startY, ev.action == MotionEvent.ACTION_UP)
                    swipeMode = 0; swipeDecided = false; return true
                }
                val dx = ev.x - startX; val dy = ev.y - startY
                val dt = (SystemClock.uptimeMillis() - downTime).coerceAtLeast(1L)
                val velocityY = dy / (dt / 1000f)
                if (abs(dy) > abs(dx) && (abs(dy) > 70f || abs(velocityY) > 900f)) {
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
        if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
        hideKeyboard(); b.etSearch.clearFocus()
        b.drawerContainer.animate().cancel()
        b.drawerContainer.visibility = View.VISIBLE
        b.drawerContainer.translationY = drawerHeight()
        b.drawerContainer.alpha = 0.2f
        b.drawerContainer.scaleX = 0.96f; b.drawerContainer.scaleY = 0.96f
        b.rvApps.scrollToPosition(0)
        appAdapter.updateList(currentDrawerList(), withEntrance = false)
        haptic(10L)
    }

    private fun updateDrawerOpenSwipe(dy: Float) {
        val maxDist = resources.displayMetrics.heightPixels.toFloat() * 0.52f
        val progress = (-dy / maxDist).coerceIn(0f, 1f)
        b.drawerContainer.translationY = (1f - progress) * drawerHeight()
        b.drawerContainer.alpha = 0.25f + 0.75f * progress
        val ds = 0.96f + 0.04f * progress
        b.drawerContainer.scaleX = ds; b.drawerContainer.scaleY = ds
        val hs = 1f - 0.10f * progress
        b.homeContainer.scaleX = hs; b.homeContainer.scaleY = hs
        b.homeContainer.alpha = 1f - 0.58f * progress
        b.homeContainer.translationY = -dp(16) * progress
    }

    private fun finishDrawerOpenSwipe(dy: Float, isUp: Boolean) {
        val dt = (SystemClock.uptimeMillis() - downTime).coerceAtLeast(1L)
        val velocity = (-dy) / (dt / 1000f)
        val threshold = resources.displayMetrics.heightPixels.toFloat() * 0.15f
        if (isUp && (-dy > threshold || velocity > 1100f)) snapDrawerOpen() else snapDrawerBackToHome()
    }

    private fun updateDrawerCloseSwipe(dy: Float) {
        val maxDist = resources.displayMetrics.heightPixels.toFloat() * 0.42f
        val progress = (dy / maxDist).coerceIn(0f, 1f)
        b.drawerContainer.translationY = progress * drawerHeight()
        b.drawerContainer.alpha = 1f - 0.85f * progress
        val ds = 1f - 0.04f * progress
        b.drawerContainer.scaleX = ds; b.drawerContainer.scaleY = ds
        val hs = 0.90f + 0.10f * progress
        b.homeContainer.scaleX = hs; b.homeContainer.scaleY = hs
        b.homeContainer.alpha = 0.42f + 0.58f * progress
        b.homeContainer.translationY = -dp(16) + dp(16) * progress
    }

    private fun finishDrawerCloseSwipe(dy: Float, isUp: Boolean) {
        val dt = (SystemClock.uptimeMillis() - downTime).coerceAtLeast(1L)
        val velocity = dy / (dt / 1000f)
        val threshold = resources.displayMetrics.heightPixels.toFloat() * 0.10f
        if (isUp && (dy > threshold || velocity > 1000f)) snapDrawerClosed() else snapDrawerOpen()
    }

    private fun snapDrawerOpen() {
        val wasClosed = !isDrawerOpen
        isDrawerOpen = true
        b.drawerContainer.visibility = View.VISIBLE
        b.drawerContainer.animate().translationY(0f).alpha(1f).scaleX(1f).scaleY(1f).setDuration(240L).setInterpolator(iosEase).start()
        b.homeContainer.animate().scaleX(0.90f).scaleY(0.90f).alpha(0.42f).translationY(-dp(16).toFloat()).setDuration(240L).setInterpolator(iosEase).start()
        if (wasClosed) { appAdapter.playEntrance(); haptic(16L) }
    }

    private fun snapDrawerBackToHome() {
        b.drawerContainer.animate().translationY(drawerHeight()).alpha(0f).scaleX(0.95f).scaleY(0.95f).setDuration(200L).setInterpolator(smooth)
            .withEndAction { if (!isDrawerOpen) b.drawerContainer.visibility = View.GONE }.start()
        b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f).setDuration(220L).setInterpolator(soft).start()
        haptic(8L)
    }

    private fun snapDrawerClosed() {
        isDrawerOpen = false; hideKeyboard(); b.etSearch.clearFocus()
        b.drawerContainer.animate().translationY(drawerHeight()).alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(220L).setInterpolator(smooth)
            .withEndAction {
                b.drawerContainer.visibility = View.GONE
                b.drawerContainer.translationY = 0f
                b.drawerContainer.scaleX = 1f; b.drawerContainer.scaleY = 1f
                b.etSearch.setText("")
            }.start()
        b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f).setDuration(240L).setInterpolator(soft).start()
        haptic(12L)
    }

    private fun setupDrawer() {
        appAdapter = AppAdapter(emptyList(), { app -> haptic(14L); launchPkg(app.packageName) }, { app, v -> startDrawerDrag(app, v) })
        b.rvApps.layoutManager = GridLayoutManager(this, 4)
        b.rvApps.adapter = appAdapter
        b.rvApps.itemAnimator?.addDuration = 160L
        b.rvApps.itemAnimator?.moveDuration = 160L
        b.etSearch.setOnDragListener { _, _ -> true }
        b.btnCloseDrawer.setOnClickListener { haptic(14L); closeDrawer() }
        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) { filterApps(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun startDrawerDrag(app: AppInfo, view: View) {
        haptic(22L); hideKeyboard(); b.etSearch.clearFocus()
        drawerDragActive = true; dropHandled = false
        b.drawerContainer.animate().translationY(b.drawerContainer.height.toFloat() * 1.05f).alpha(0.12f).setDuration(220L).setInterpolator(smooth).start()
        val data = ClipData.newIntent("phantom_pin", Intent())
        val shadow = View.DragShadowBuilder(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) view.startDragAndDrop(data, shadow, app, 0)
        else { @Suppress("DEPRECATION") view.startDrag(data, shadow, app, 0) }
    }

    private fun openDrawer() {
        if (isDrawerOpen) return
        if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
        hideKeyboard(); b.etSearch.clearFocus()
        b.drawerContainer.animate().cancel()
        b.rvApps.scrollToPosition(0)
        b.drawerContainer.visibility = View.VISIBLE
        b.drawerContainer.alpha = 0f
        b.drawerContainer.translationY = dp(80).toFloat()
        b.drawerContainer.scaleX = 0.95f; b.drawerContainer.scaleY = 0.95f
        appAdapter.updateList(currentDrawerList(), withEntrance = true)
        snapDrawerOpen()
    }

    private fun closeDrawer() {
        if (!isDrawerOpen) return
        snapDrawerClosed()
    }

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
            override fun onStopTrackingTouch(sb: SeekBar?) { haptic(12L) }
        })
        b.btnNotifAccess.setOnClickListener { bounce(it); openIntent(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Notification access unavailable") }
        b.btnSystemShade.setOnClickListener { bounce(it); expandShade() }
    }

    private fun openQs() {
        if (isQsOpen) return
        if (::homeCanvas.isInitialized) homeCanvas.cancelTouch()
        isQsOpen = true; fillNotifications()
        val h = resources.displayMetrics.heightPixels.toFloat()
        b.qsContainer.visibility = View.VISIBLE; b.qsContainer.alpha = 0f; b.qsContainer.translationY = -h * 0.75f
        b.qsContainer.animate().alpha(1f).translationY(0f).setDuration(340L).setInterpolator(iosEase).start()
        b.homeContainer.animate().scaleX(0.92f).scaleY(0.92f).alpha(0.55f).setDuration(280L).setInterpolator(iosEase).start()
        haptic(18L)
    }

    private fun closeQs() {
        if (!isQsOpen) return
        isQsOpen = false
        val h = resources.displayMetrics.heightPixels.toFloat()
        b.qsContainer.animate().alpha(0f).translationY(-h * 0.75f).setDuration(240L).setInterpolator(smooth)
            .withEndAction { b.qsContainer.visibility = View.GONE }.start()
        b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(280L).setInterpolator(soft).start()
        haptic(12L)
    }

    private fun fillNotifications() {
        b.llNotifications.removeAllViews()
        val listener = PhantomNotificationListener.instance
        var count = 0
        if (listener != null) {
            try {
                listener.activeNotifications?.take(6)?.forEach { sbn ->
                    val ex = sbn.notification.extras
                    val t = ex.getCharSequence("android.title")?.toString() ?: "Notification"
                    val txt = ex.getCharSequence("android.text")?.toString() ?: sbn.packageName
                    addNotifCard(t, txt); count++
                }
            } catch (_: Exception) {}
        }
        if (count == 0) {
            addNotifCard("Phantom Control Center", "Pull down anytime for Realme-style quick toggles & brightness.")
            addNotifCard("Battery & System", "ColorOS smooth mode active • All services normal")
            addNotifCard("Tip: Free Placement", "Drawer se app drag karke Home pe kahin bhi drop karo.")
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

        private fun bounce(v: View) {
        v.animate().scaleX(0.82f).scaleY(0.82f).setDuration(70L).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(240L).setInterpolator(bouncy).start()
        }.start()
        haptic(14L)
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

    private fun setupDock() {
        b.dockPhone.setOnClickListener { dockTap(it); openIntent(Intent(Intent.ACTION_DIAL), "Dialer not found") }
        b.dockMessages.setOnClickListener { dockTap(it); openIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING), "Messages not found") }
        b.dockBrowser.setOnClickListener { dockTap(it); openIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")), "Browser not found") }
        b.dockCamera.setOnClickListener { dockTap(it); openIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera not found") }
        b.dockDrawer.setOnClickListener { dockTap(it); openDrawer() }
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
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) try { startActivity(i) } catch (_: Exception) { Toast.makeText(this, "Unable to open", Toast.LENGTH_SHORT).show() }
        else Toast.makeText(this, "App not found", Toast.LENGTH_SHORT).show()
    }

    private fun openIntent(i: Intent, msg: String) {
        try { startActivity(i) } catch (_: Exception) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun dockTap(v: View) {
        v.animate().scaleX(0.72f).scaleY(0.72f).translationY(6f).setDuration(70L).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(260L).setInterpolator(bouncy).start()
        }.start()
        haptic(12L)
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(b.root.windowToken, 0)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun haptic(ms: Long) {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createOneShot(ms, 140))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(ms)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(ticker)
        if (isTorchOn) try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.cameraIdList.firstOrNull()?.let { cm.setTorchMode(it, false) }
        } catch (_: Exception) {}
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (isQsOpen) closeQs() else if (isDrawerOpen) closeDrawer()
    }
}

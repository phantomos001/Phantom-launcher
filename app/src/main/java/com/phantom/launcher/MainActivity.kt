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
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.phantom.launcher.databinding.ActivityMainBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private lateinit var appAdapter: AppAdapter
    private lateinit var homeAdapter: HomeAppAdapter
    private val handler = Handler(Looper.getMainLooper())
    private var allApps: List<AppInfo> = emptyList()
    private var pinned: MutableList<String> = mutableListOf()
    private var isDrawerOpen = false
    private var isQsOpen = false
    private var isTorchOn = false
    private var isReordering = false
    private var autoRotateOn = true
    private var startX = 0f
    private var startY = 0f
    private val bouncy = OvershootInterpolator(2.2f)
    private val soft = OvershootInterpolator(1.35f)
    private val smooth = DecelerateInterpolator(1.6f)

    private val ticker = object : Runnable {
        override fun run() {
            val now = Date()
            val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val d = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now)
            b.tvTime.text = t
            b.tvDate.text = d
            b.tvQsDate.text = d
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.rvHomeApps.clipChildren = false
        b.rvHomeApps.clipToPadding = false
        b.rvApps.clipChildren = false
        b.rvApps.clipToPadding = false
        loadPrefs()
        setupDrawer()
        setupHomeGrid()
        setupDrawerDropZone()
        setupDock()
        setupQs()
        loadApps()
        animateEntrance()
        handler.post(ticker)
    }

    private fun animateEntrance() {
        b.clockCard.alpha = 0f; b.clockCard.scaleX = 0.8f; b.clockCard.scaleY = 0.8f; b.clockCard.translationY = -30f
        b.clockCard.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(450L).setInterpolator(bouncy).start()
        b.llDock.alpha = 0f; b.llDock.translationY = 70f
        b.llDock.animate().alpha(1f).translationY(0f).setStartDelay(120L).setDuration(430L).setInterpolator(bouncy).start()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (isReordering) return super.dispatchTouchEvent(ev)
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> { startX = ev.x; startY = ev.y }
            MotionEvent.ACTION_UP -> {
                if (isReordering) return super.dispatchTouchEvent(ev)
                val dx = ev.x - startX; val dy = ev.y - startY
                if (abs(dy) > abs(dx) && abs(dy) > 85f) {
                    if (!isQsOpen && !isDrawerOpen && dy > 85f) { openQs(); return true }
                    if (isQsOpen && dy < -80f) { closeQs(); return true }
                    if (!isDrawerOpen && !isQsOpen && dy < -85f) { openDrawer(); return true }
                    if (isDrawerOpen && dy > 85f && !b.rvApps.canScrollVertically(-1)) { closeDrawer(); return true }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun loadPrefs() {
        pinned = (getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE).getStringSet("pinned_apps", null) ?: emptySet()).toMutableList()
    }
    private fun savePinned(order: List<String>) {
        pinned = order.toMutableList()
        getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE).edit().putStringSet("pinned_apps", order.toSet()).apply()
    }

    private fun setupDrawer() {
        appAdapter = AppAdapter(emptyList(), { app -> haptic(14L); launchPkg(app.packageName) }, { app, v -> startAppDrag(app, v) })
        b.rvApps.layoutManager = GridLayoutManager(this, 4)
        b.rvApps.adapter = appAdapter
        b.rvApps.itemAnimator?.addDuration = 180L
        b.rvApps.itemAnimator?.moveDuration = 180L
        b.etSearch.setOnDragListener { _, _ -> true }
        b.btnCloseDrawer.setOnClickListener { haptic(14L); closeDrawer() }
        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) { filterApps(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun startAppDrag(app: AppInfo, view: View) {
        haptic(20L)
        hideKeyboard()
        b.etSearch.clearFocus()
        showDropZone()
        val data = ClipData.newIntent("phantom_pin", Intent())
        val shadow = View.DragShadowBuilder(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) view.startDragAndDrop(data, shadow, app, 0)
        else { @Suppress("DEPRECATION") view.startDrag(data, shadow, app, 0) }
    }

    private fun setupDrawerDropZone() {
        b.dropZoneDrawer.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> { b.dropZoneDrawer.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120L).setInterpolator(bouncy).start(); true }
                DragEvent.ACTION_DRAG_EXITED -> { b.dropZoneDrawer.animate().scaleX(1f).scaleY(1f).setDuration(120L).start(); true }
                DragEvent.ACTION_DROP -> { (event.localState as? AppInfo)?.let { pinApp(it); closeDrawer() }; true }
                DragEvent.ACTION_DRAG_ENDED -> { hideDropZone(); true }
                else -> true
            }
        }
    }
    private fun showDropZone() {
        b.dropZoneDrawer.visibility = View.VISIBLE; b.dropZoneDrawer.alpha = 0f; b.dropZoneDrawer.scaleX = 0.7f; b.dropZoneDrawer.scaleY = 0.7f
        b.dropZoneDrawer.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240L).setInterpolator(bouncy).start()
    }
    private fun hideDropZone() {
        b.dropZoneDrawer.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(150L).withEndAction { b.dropZoneDrawer.visibility = View.GONE }.start()
    }
    private fun pinApp(app: AppInfo) {
        if (!pinned.contains(app.packageName)) { pinned.add(app.packageName); savePinned(pinned) }
        refreshHome(); haptic(24L)
        Toast.makeText(this, "${app.label} pinned to Home", Toast.LENGTH_SHORT).show()
    }

    private fun setupHomeGrid() {
        homeAdapter = HomeAppAdapter(mutableListOf(), { app -> haptic(14L); launchPkg(app.packageName) }, { order -> if (order.isNotEmpty()) savePinned(order) })
        b.rvHomeApps.layoutManager = GridLayoutManager(this, 4)
        b.rvHomeApps.adapter = homeAdapter
        b.rvHomeApps.itemAnimator?.addDuration = 200L
        b.rvHomeApps.itemAnimator?.moveDuration = 200L
        val helper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT, 0) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                homeAdapter.moveItem(vh.bindingAdapterPosition, target.bindingAdapterPosition); return true
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {}
            override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, state: Int) {
                super.onSelectedChanged(vh, state)
                if (state == ItemTouchHelper.ACTION_STATE_DRAG) {
                    isReordering = true; haptic(18L)
                    vh?.itemView?.animate()?.scaleX(1.12f)?.scaleY(1.12f)?.setDuration(120L)?.setInterpolator(bouncy)?.start()
                }
            }
            override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                super.clearView(rv, vh); isReordering = false
                vh.itemView.animate().scaleX(1f).scaleY(1f).setDuration(260L).setInterpolator(bouncy).start()
                homeAdapter.persistOrder()
            }
        })
        helper.attachToRecyclerView(b.rvHomeApps)
    }
    private fun refreshHome() {
        val set = pinned.toSet()
        homeAdapter.updateList(if (set.isNotEmpty()) allApps.filter { set.contains(it.packageName) } else allApps.take(8))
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
        isQsOpen = true
        fillNotifications()
        val h = resources.displayMetrics.heightPixels.toFloat()
        b.qsContainer.visibility = View.VISIBLE; b.qsContainer.alpha = 0f; b.qsContainer.translationY = -h * 0.75f
        b.qsContainer.animate().alpha(1f).translationY(0f).setDuration(360L).setInterpolator(soft).start()
        b.homeContainer.animate().scaleX(0.92f).scaleY(0.92f).alpha(0.55f).setDuration(300L).setInterpolator(soft).start()
        haptic(18L)
    }
    private fun closeQs() {
        if (!isQsOpen) return
        isQsOpen = false
        val h = resources.displayMetrics.heightPixels.toFloat()
        b.qsContainer.animate().alpha(0f).translationY(-h * 0.75f).setDuration(250L).setInterpolator(smooth)
            .withEndAction { b.qsContainer.visibility = View.GONE }.start()
        b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(300L).setInterpolator(soft).start()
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
            addNotifCard("Tip: Drag & Drop", "Long-press an app in Drawer and drop on top bar to pin on Home.")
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
            isTorchOn = !isTorchOn
            cm.setTorchMode(id, isTorchOn)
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

    private fun openDrawer() {
        if (isDrawerOpen) return
        isDrawerOpen = true; hideKeyboard(); b.etSearch.clearFocus()
        b.drawerContainer.visibility = View.VISIBLE; b.drawerContainer.alpha = 0f; b.drawerContainer.translationY = 180f
        b.drawerContainer.animate().alpha(1f).translationY(0f).setDuration(360L).setInterpolator(soft).start()
        b.homeContainer.animate().scaleX(0.90f).scaleY(0.90f).alpha(0.45f).translationY(-20f).setDuration(320L).setInterpolator(soft).start()
        appAdapter.updateList(currentDrawerList())
        haptic(18L)
    }
    private fun currentDrawerList(): List<AppInfo> {
        val q = b.etSearch.text?.toString()?.trim()?.lowercase().orEmpty()
        return if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) }
    }
    private fun closeDrawer() {
        if (!isDrawerOpen) return
        isDrawerOpen = false; hideKeyboard(); b.dropZoneDrawer.visibility = View.GONE; b.etSearch.clearFocus()
        b.drawerContainer.animate().alpha(0f).translationY(180f).setDuration(230L).setInterpolator(smooth)
            .withEndAction { b.drawerContainer.visibility = View.GONE; b.etSearch.setText("") }.start()
        b.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f).translationY(0f).setDuration(300L).setInterpolator(soft).start()
        haptic(14L)
    }

    private fun loadApps() {
        val pm = packageManager
        allApps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
            .sortedBy { it.label.lowercase() }
        appAdapter.updateList(allApps)
        refreshHome()
        b.tvAppCount.text = "${allApps.size} Apps installed"
    }
    private fun filterApps(q: String) {
        val s = q.trim().lowercase()
        appAdapter.updateList(if (s.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(s) })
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
    private fun haptic(ms: Long) {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else { @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) vib.vibrate(VibrationEffect.createOneShot(ms, 140))
        else { @Suppress("DEPRECATION") vib.vibrate(ms) }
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

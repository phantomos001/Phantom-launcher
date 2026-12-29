package com.phantom.launcher

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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

    private lateinit var binding: ActivityMainBinding
    private lateinit var appAdapter: AppAdapter
    private lateinit var homeAppAdapter: HomeAppAdapter
    private val handler = Handler(Looper.getMainLooper())
    private var allApps: List<AppInfo> = emptyList()
    private var pinnedPackages: MutableList<String> = mutableListOf()
    private var isDrawerOpen = false
    private var isQsOpen = false
    private var isTorchOn = false
    private var autoRotateOn = true
    private var gestureStartX = 0f
    private var gestureStartY = 0f
    private val spring = OvershootInterpolator(1.15f)
    private val smooth = DecelerateInterpolator(1.6f)

    private val timeRunnable = object : Runnable {
        override fun run() {
            val now = Date()
            binding.tvTime.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val dateStr = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now)
            binding.tvDate.text = dateStr
            binding.tvQsDate.text = dateStr
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        loadPrefs()
        setupDrawer()
        setupHomeGridWithDragDrop()
        setupDropZone()
        setupDock()
        setupControlCenter()
        loadInstalledApps()
        playEntranceAnimations()
        handler.post(timeRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeRunnable)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            isQsOpen -> closeControlCenter()
            isDrawerOpen -> closeDrawer()
            else -> {}
        }
    }

    private fun playEntranceAnimations() {
        binding.clockCard.alpha = 0f
        binding.clockCard.translationY = -40f
        binding.clockCard.animate().alpha(1f).translationY(0f)
            .setDuration(420L).setInterpolator(spring).start()
        binding.llDock.alpha = 0f
        binding.llDock.translationY = 80f
        binding.llDock.animate().alpha(1f).translationY(0f)
            .setStartDelay(120L).setDuration(400L).setInterpolator(spring).start()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                gestureStartX = ev.x
                gestureStartY = ev.y
            }
            MotionEvent.ACTION_UP -> {
                val dx = ev.x - gestureStartX
                val dy = ev.y - gestureStartY
                if (abs(dy) > abs(dx) && abs(dy) > 85f) {
                    if (!isQsOpen && !isDrawerOpen && dy > 85f) {
                        openControlCenter(); return true
                    }
                    if (isQsOpen && dy < -80f) {
                        closeControlCenter(); return true
                    }
                    if (!isDrawerOpen && !isQsOpen && dy < -85f) {
                        openDrawer(); return true
                    }
                    if (isDrawerOpen && dy > 85f && !binding.rvApps.canScrollVertically(-1)) {
                        closeDrawer(); return true
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun loadPrefs() {
        val prefs = getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE)
        pinnedPackages = (prefs.getStringSet("pinned_apps", null) ?: emptySet()).toMutableList()
    }

    private fun savePinnedOrder(order: List<String>) {
        pinnedPackages = order.toMutableList()
        getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE)
            .edit().putStringSet("pinned_apps", order.toSet()).apply()
    }

    private fun setupDrawer() {
        appAdapter = AppAdapter(
            emptyList(),
            onAppClick = { app ->
                triggerSoftHaptic(14L)
                launchAppByPackage(app.packageName)
            },
            onStartDrag = { app, view -> startAppDrag(app, view) }
        )
        binding.rvApps.layoutManager = GridLayoutManager(this, 4)
        binding.rvApps.adapter = appAdapter
        binding.btnCloseDrawer.setOnClickListener {
            triggerSoftHaptic(14L)
            closeDrawer()
        }
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                filterApps(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }
        private fun startAppDrag(app: AppInfo, view: View) {
        triggerSoftHaptic(20L)
        showDropZone()
        binding.drawerContainer.animate().alpha(0.25f).setDuration(180L).start()
        val data = ClipData.newPlainText("pkg", app.packageName)
        val shadow = View.DragShadowBuilder(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            view.startDragAndDrop(data, shadow, app, 0)
        } else {
            @Suppress("DEPRECATION") view.startDrag(data, shadow, app, 0)
        }
    }

    private fun setupDropZone() {
        binding.dropZoneHome.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    binding.dropZoneHome.animate().scaleX(1.04f).scaleY(1.04f).setDuration(120L).start(); true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    binding.dropZoneHome.animate().scaleX(1f).scaleY(1f).setDuration(120L).start(); true
                }
                DragEvent.ACTION_DROP -> {
                    (event.localState as? AppInfo)?.let { pinAppToHome(it) }; true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    hideDropZone(); binding.drawerContainer.alpha = 1f; true
                }
                else -> true
            }
        }
    }

    private fun showDropZone() {
        binding.dropZoneHome.visibility = View.VISIBLE
        binding.dropZoneHome.alpha = 0f
        binding.dropZoneHome.translationY = -40f
        binding.dropZoneHome.animate().alpha(1f).translationY(0f)
            .setDuration(200L).setInterpolator(spring).start()
    }

    private fun hideDropZone() {
        binding.dropZoneHome.animate().alpha(0f).translationY(-40f).setDuration(180L)
            .withEndAction { binding.dropZoneHome.visibility = View.GONE }.start()
    }

    private fun pinAppToHome(app: AppInfo) {
        if (!pinnedPackages.contains(app.packageName)) {
            pinnedPackages.add(app.packageName)
            savePinnedOrder(pinnedPackages)
        }
        refreshHomeApps()
        closeDrawer()
        triggerSoftHaptic(24L)
        Toast.makeText(this, "${app.label} pinned to Home", Toast.LENGTH_SHORT).show()
    }

    private fun setupHomeGridWithDragDrop() {
        homeAppAdapter = HomeAppAdapter(
            mutableListOf(),
            onAppClick = { app ->
                triggerSoftHaptic(14L)
                launchAppByPackage(app.packageName)
            },
            onOrderChanged = { order -> if (order.isNotEmpty()) savePinnedOrder(order) }
        )
        binding.rvHomeApps.layoutManager = GridLayoutManager(this, 4)
        binding.rvHomeApps.adapter = homeAppAdapter
        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT, 0
        ) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                homeAppAdapter.moveItem(vh.bindingAdapterPosition, target.bindingAdapterPosition)
                return true
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {}
            override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(vh, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) triggerSoftHaptic(18L)
            }
            override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                super.clearView(rv, vh)
                homeAppAdapter.persistOrder()
            }
        })
        touchHelper.attachToRecyclerView(binding.rvHomeApps)
    }

    private fun refreshHomeApps() {
        val list = if (pinnedPackages.isNotEmpty()) {
            pinnedPackages.mapNotNull { pkg -> allApps.firstOrNull { it.packageName == pkg } }
        } else allApps.take(8)
        homeAppAdapter.updateList(list)
    }

    private fun setupControlCenter() {
        binding.btnCloseQs.setOnClickListener { closeControlCenter() }
        binding.btnCloseQsBottom.setOnClickListener { closeControlCenter() }
        binding.btnQsSettings.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_SETTINGS), "Settings unavailable")
        }
        binding.tileWifiBig.setOnClickListener {
            bounceTile(it)
            openSystemIntent(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    Intent(Settings.Panel.ACTION_WIFI)
                else Intent(Settings.ACTION_WIFI_SETTINGS),
                "Wi-Fi panel unavailable"
            )
        }
        binding.tileBluetooth.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth unavailable")
        }
        binding.tileFlashlight.setOnClickListener { bounceTile(it); toggleFlashlight() }
        binding.tileAirplane.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), "Airplane mode unavailable")
        }
        binding.tileRotate.setOnClickListener {
            bounceTile(it)
            autoRotateOn = !autoRotateOn
            binding.tileRotate.setBackgroundResource(
                if (autoRotateOn) R.drawable.bg_bento_tile_active else R.drawable.bg_bento_tile
            )
        }
        binding.tileSound.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_SOUND_SETTINGS), "Sound settings unavailable")
        }
        binding.seekBrightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) window.attributes = window.attributes.apply {
                    screenBrightness = (progress / 100f).coerceIn(0.02f, 1f)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) { triggerSoftHaptic(12L) }
        })
        binding.btnNotifAccess.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Notification access unavailable")
        }
        binding.btnSystemShade.setOnClickListener { bounceTile(it); expandNativeStatusBar() }
    }

        private fun openControlCenter() {
        if (isQsOpen) return
        isQsOpen = true
        populateNotifications()
        val h = resources.displayMetrics.heightPixels.toFloat()
        binding.qsContainer.visibility = View.VISIBLE
        binding.qsContainer.alpha = 0f
        binding.qsContainer.translationY = -h
        binding.qsContainer.animate().alpha(1f).translationY(0f)
            .setDuration(320L).setInterpolator(smooth).start()
        binding.homeContainer.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.55f)
            .setDuration(280L).setInterpolator(smooth).start()
        triggerSoftHaptic(18L)
    }

    private fun closeControlCenter() {
        if (!isQsOpen) return
        isQsOpen = false
        val h = resources.displayMetrics.heightPixels.toFloat()
        binding.qsContainer.animate().alpha(0f).translationY(-h)
            .setDuration(260L).setInterpolator(smooth)
            .withEndAction { binding.qsContainer.visibility = View.GONE }.start()
        binding.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(260L).setInterpolator(spring).start()
        triggerSoftHaptic(12L)
    }

    private fun populateNotifications() {
        binding.llNotifications.removeAllViews()
        var count = 0
        val listener = PhantomNotificationListener.instance
        if (listener != null) {
            try {
                listener.activeNotifications?.take(6)?.forEach { sbn ->
                    val extras = sbn.notification.extras
                    val title = extras.getCharSequence("android.title")?.toString() ?: "Notification"
                    val text = extras.getCharSequence("android.text")?.toString() ?: sbn.packageName
                    addNotificationCard(title, text)
                    count++
                }
            } catch (_: Exception) {}
        }
        if (count == 0) {
            addNotificationCard("Phantom Control Center", "Pull down anytime for quick toggles & brightness.")
            addNotificationCard("Battery & System", "ColorOS smooth mode active")
            addNotificationCard("Tip: Drag & Drop", "Long-press an app in Drawer and drag up to pin on Home.")
        }
    }

    private fun addNotificationCard(title: String, body: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(32, 24, 32, 24)
            background = getDrawable(R.drawable.bg_notif_card)
        }
        card.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = body
            setTextColor(0xCCFFFFFF.toInt())
            textSize = 12f
            setPadding(0, 6, 0, 0)
        })
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 18 }
        binding.llNotifications.addView(card)
    }

    private fun bounceTile(view: View) {
        view.animate().scaleX(0.90f).scaleY(0.90f).setDuration(65L)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(180L)
                    .setInterpolator(spring).start()
            }.start()
        triggerSoftHaptic(14L)
    }

    private fun toggleFlashlight() {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            isTorchOn = !isTorchOn
            cm.setTorchMode(cameraId, isTorchOn)
            binding.tileFlashlight.setBackgroundResource(
                if (isTorchOn) R.drawable.bg_bento_tile_active else R.drawable.bg_bento_tile
            )
        } catch (_: Exception) {
            Toast.makeText(this, "Flashlight unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun expandNativeStatusBar() {
        try {
            val service = getSystemService(Context.STATUS_BAR_SERVICE)
            service.javaClass.getMethod("expandNotificationsPanel").invoke(service)
            closeControlCenter()
        } catch (_: Exception) {
            Toast.makeText(this, "Pull down from status bar", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupDock() {
        binding.dockPhone.setOnClickListener {
            animateDockTap(it)
            openSystemIntent(Intent(Intent.ACTION_DIAL), "Dialer not found")
        }
        binding.dockMessages.setOnClickListener {
            animateDockTap(it)
            openSystemIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING), "Messages app not found")
        }
        binding.dockBrowser.setOnClickListener {
            animateDockTap(it)
            openSystemIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")), "Browser not found")
        }
        binding.dockCamera.setOnClickListener {
            animateDockTap(it)
            openSystemIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera not found")
        }
        binding.dockDrawer.setOnClickListener {
            animateDockTap(it)
            openDrawer()
        }
    }
        private fun openSystemIntent(intent: Intent, errorMessage: String) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, errorMessage, Toast.LENGTH_SHORT).show()
        }
    }

    private fun animateDockTap(view: View) {
        view.animate().scaleX(0.82f).scaleY(0.82f).setDuration(70L)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(220L)
                    .setInterpolator(spring).start()
            }.start()
        triggerSoftHaptic(14L)
    }

    private fun openDrawer() {
        if (isDrawerOpen) return
        isDrawerOpen = true
        val h = resources.displayMetrics.heightPixels.toFloat()
        binding.drawerContainer.visibility = View.VISIBLE
        binding.drawerContainer.alpha = 0f
        binding.drawerContainer.translationY = h * 0.35f
        binding.drawerContainer.animate().alpha(1f).translationY(0f)
            .setDuration(300L).setInterpolator(smooth).start()
        binding.homeContainer.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.55f)
            .setDuration(260L).setInterpolator(smooth).start()
        triggerSoftHaptic(16L)
    }

    private fun closeDrawer() {
        if (!isDrawerOpen) return
        isDrawerOpen = false
        val h = resources.displayMetrics.heightPixels.toFloat()
        binding.drawerContainer.animate().alpha(0f).translationY(h * 0.35f)
            .setDuration(260L).setInterpolator(smooth)
            .withEndAction {
                binding.drawerContainer.visibility = View.GONE
                binding.etSearch.setText("")
            }.start()
        binding.homeContainer.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(260L).setInterpolator(spring).start()
        triggerSoftHaptic(12L)
    }

        private fun loadInstalledApps() {
        Thread {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packageManager.queryIntentActivities(intent, 0).map { info ->
                AppInfo(
                    label = info.loadLabel(packageManager).toString(),
                    packageName = info.activityInfo.packageName,
                    icon = info.loadIcon(packageManager)
                )
            }.distinctBy { it.packageName }
                .filter { it.packageName != packageName }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
            runOnUiThread {
                allApps = apps
                appAdapter.updateList(apps)
                refreshHomeApps()
            }
        }.start()
    }

    private fun filterApps(query: String) {
        appAdapter.updateList(
            if (query.isBlank()) allApps
            else allApps.filter { it.label.contains(query, ignoreCase = true) }
        )
    }

    private fun launchAppByPackage(pkg: String) {
        try {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                if (isDrawerOpen) closeDrawer()
            } else Toast.makeText(this, "App not found", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "App open nahi hua", Toast.LENGTH_SHORT).show()
        }
    }

    private fun triggerSoftHaptic(durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION") vibrator.vibrate(durationMs)
                }
            }
        } catch (_: Exception) {}
    }
    }

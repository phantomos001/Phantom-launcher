package com.phantom.launcher

import android.content.Context
import android.content.Intent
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
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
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

    private var gestureStartX = 0f
    private var gestureStartY = 0f

    private val spring = OvershootInterpolator(1.15f)
    private val smooth = DecelerateInterpolator(1.6f)

    private val timeRunnable = object : Runnable {
        override fun run() {
            val now = Date()
            binding.tvTime.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            binding.tvDate.text = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        loadPinnedPackages()
        setupDrawer()
        setupHomeGrid()
        setupDock()
        setupQuickSettings()
        loadInstalledApps()
        playEntranceAnimations()

        handler.post(timeRunnable)
    }

    private fun playEntranceAnimations() {
        binding.clockCard.alpha = 0f
        binding.clockCard.translationY = -45f
        binding.clockCard.scaleX = 0.9f
        binding.clockCard.scaleY = 0.9f
        binding.clockCard.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(60L)
            .setDuration(420L)
            .setInterpolator(spring)
            .start()

        binding.llDock.alpha = 0f
        binding.llDock.translationY = 80f
        binding.llDock.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(140L)
            .setDuration(400L)
            .setInterpolator(spring)
            .start()
    }

    // Swipe UP -> App Drawer | Swipe DOWN -> Quick Settings
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                gestureStartX = ev.x
                gestureStartY = ev.y
            }
            MotionEvent.ACTION_UP -> {
                val dx = ev.x - gestureStartX
                val dy = ev.y - gestureStartY
                val absDx = abs(dx)
                val absDy = abs(dy)

                if (absDy > absDx && absDy > 90f) {
                    // Swipe DOWN from top / home -> Quick Settings
                    if (!isQsOpen && !isDrawerOpen && dy > 90f) {
                        openQuickSettings()
                        return true
                    }
                    if (isQsOpen && dy < -80f) {
                        closeQuickSettings()
                        return true
                    }

                    // Swipe UP -> App Drawer
                    if (!isDrawerOpen && !isQsOpen && dy < -90f) {
                        openDrawer()
                        return true
                    }
                    if (isDrawerOpen && dy > 90f) {
                        if (!binding.rvApps.canScrollVertically(-1)) {
                            closeDrawer()
                            return true
                        }
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun loadPinnedPackages() {
        val prefs = getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("pinned_apps", null)
        pinnedPackages = if (saved != null) {
            saved.toMutableList()
        } else {
            mutableListOf()
        }
    }

    private fun savePinnedPackages() {
        val prefs = getSharedPreferences("phantom_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("pinned_apps", pinnedPackages.toSet()).apply()
    }

    private fun setupDrawer() {
        appAdapter = AppAdapter(
            emptyList(),
            onAppClick = { app ->
                triggerSoftHaptic(14L)
                launchAppByPackage(app.packageName)
            },
            onAppLongClick = { app ->
                togglePinApp(app)
            }
        )
        binding.rvApps.layoutManager = GridLayoutManager(this, 4)
        binding.rvApps.adapter = appAdapter
        binding.rvApps.itemAnimator?.addDuration = 180L

        binding.btnCloseDrawer.setOnClickListener {
            triggerSoftHaptic(14L)
            closeDrawer()
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterApps(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupHomeGrid() {
        homeAppAdapter = HomeAppAdapter(emptyList()) { app ->
            triggerSoftHaptic(14L)
            launchAppByPackage(app.packageName)
        }
        binding.rvHomeApps.layoutManager = GridLayoutManager(this, 4)
        binding.rvHomeApps.adapter = homeAppAdapter
        binding.rvHomeApps.itemAnimator?.addDuration = 180L
    }

    private fun togglePinApp(app: AppInfo) {
        triggerSoftHaptic(22L)
        if (pinnedPackages.contains(app.packageName)) {
            pinnedPackages.remove(app.packageName)
            Toast.makeText(this, "${app.label} removed from Home", Toast.LENGTH_SHORT).show()
        } else {
            pinnedPackages.add(app.packageName)
            Toast.makeText(this, "${app.label} added to Home Screen", Toast.LENGTH_SHORT).show()
        }
        savePinnedPackages()
        refreshHomeApps()
    }

    private fun refreshHomeApps() {
        val pkgSet = pinnedPackages.toSet()
        val homeList = if (pkgSet.isNotEmpty()) {
            allApps.filter { pkgSet.contains(it.packageName) }
        } else {
            allApps.take(8) // Default top 8 apps
        }
        homeAppAdapter.updateList(homeList)
    }

    private fun setupQuickSettings() {
        binding.btnCloseQs.setOnClickListener {
            triggerSoftHaptic(14L)
            closeQuickSettings()
        }

        // Real Flashlight Toggle
        binding.tileFlashlight.setOnClickListener {
            bounceTile(it)
            toggleFlashlight()
        }

        // Wi-Fi Panel
        binding.tileWifi.setOnClickListener {
            bounceTile(it)
            openSystemIntent(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                },
                "Wi-Fi panel unavailable"
            )
        }

        // Bluetooth Settings
        binding.tileBluetooth.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth unavailable")
        }

        // Sound Settings
        binding.tileSound.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_SOUND_SETTINGS), "Sound settings unavailable")
        }

        // Notification Listener Settings
        binding.tileNotifications.setOnClickListener {
            bounceTile(it)
            openSystemIntent(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "Notification settings unavailable"
            )
        }

        // Device Settings
        binding.tileSettings.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_SETTINGS), "Settings unavailable")
        }

        // Native Notification Shade
        binding.btnSystemShade.setOnClickListener {
            bounceTile(it)
            expandNativeStatusBar()
        }
    }

    private fun bounceTile(view: View) {
        view.animate()
            .scaleX(0.90f)
            .scaleY(0.90f)
            .setDuration(65L)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(spring)
                    .start()
            }
            .start()
        triggerSoftHaptic(14L)
    }

    private fun toggleFlashlight() {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return

            isTorchOn = !isTorchOn
            cameraManager.setTorchMode(cameraId, isTorchOn)

            binding.tileFlashlight.setBackgroundResource(
                if (isTorchOn) R.drawable.bg_qs_tile_active else R.drawable.bg_qs_tile
            )
        } catch (_: Exception) {
            Toast.makeText(this, "Flashlight unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private fun expandNativeStatusBar() {
        try {
            val service = getSystemService(Context.STATUS_BAR_SERVICE)
            val method = service.javaClass.getMethod("expandNotificationsPanel")
            method.invoke(service)
            closeQuickSettings()
        } catch (_: Exception) {
            Toast.makeText(this, "Pull down from status bar", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openQuickSettings() {
        if (isQsOpen) return
        isQsOpen = true
        binding.qsContainer.visibility = View.VISIBLE
        binding.qsContainer.alpha = 0f
        binding.qsContainer.translationY = -binding.qsContainer.height.toFloat().coerceAtLeast(320f)

        binding.qsContainer.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(280L)
            .setInterpolator(spring)
            .start()

        binding.homeContainer.animate()
            .scaleX(0.94f)
            .scaleY(0.94f)
            .alpha(0.6f)
            .setDuration(260L)
            .setInterpolator(smooth)
            .start()

        triggerSoftHaptic(18L)
    }

    private fun closeQuickSettings() {
        if (!isQsOpen) return
        isQsOpen = false

        binding.qsContainer.animate()
            .alpha(0f)
            .translationY(-binding.qsContainer.height.toFloat().coerceAtLeast(320f))
            .setDuration(220L)
            .setInterpolator(smooth)
            .withEndAction {
                binding.qsContainer.visibility = View.GONE
            }
            .start()

        binding.homeContainer.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(240L)
            .setInterpolator(spring)
            .start()

        triggerSoftHaptic(12L)
    }

    private fun setupDock() {
        binding.dockPhone.setOnClickListener {
            animateDockTap(it)
            launchSafeIntent(Intent(Intent.ACTION_DIAL), "Dialer not found")
        }
        binding.dockMessages.setOnClickListener {
            animateDockTap(it)
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
            launchSafeIntent(intent, "Messages app not found")
        }
        binding.dockBrowser.setOnClickListener {
            animateDockTap(it)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            launchSafeIntent(intent, "Browser not found")
        }
        binding.dockCamera.setOnClickListener {
            animateDockTap(it)
            launchSafeIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera not found")
        }
        binding.dockDrawer.setOnClickListener {
            animateDockTap(it)
            openDrawer()
        }
    }

    private fun openDrawer() {
        if (isDrawerOpen) return
        isDrawerOpen = true

        binding.drawerContainer.visibility = View.VISIBLE
        binding.drawerContainer.alpha = 0f
        binding.drawerContainer.translationY = 180f
        binding.drawerContainer.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(300L)
            .setInterpolator(smooth)
            .start()

        binding.homeContainer.animate()
            .scaleX(0.90f)
            .scaleY(0.90f)
            .alpha(0.45f)
            .translationY(-24f)
            .setDuration(300L)
            .setInterpolator(smooth)
            .start()

        appAdapter.updateList(appAdapterApps())
        triggerSoftHaptic(18L)
    }

    private fun appAdapterApps(): List<AppInfo> {
        val q = binding.etSearch.text?.toString()?.trim()?.lowercase().orEmpty()
        return if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) }
    }

    private fun closeDrawer() {
        if (!isDrawerOpen) return
        isDrawerOpen = false

        binding.drawerContainer.animate()
            .alpha(0f)
            .translationY(180f)
            .setDuration(240L)
            .setInterpolator(smooth)
            .withEndAction {
                binding.drawerContainer.visibility = View.GONE
                binding.etSearch.setText("")
            }
            .start()

        binding.homeContainer.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .translationY(0f)
            .setDuration(260L)
            .setInterpolator(spring)
            .start()

        triggerSoftHaptic(14L)
    }

    private fun loadInstalledApps() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = pm.queryIntentActivities(intent, 0)

        val list = mutableListOf<AppInfo>()
        for (ri in resolveInfos) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName) continue
            val label = ri.loadLabel(pm).toString()
            val icon = ri.loadIcon(pm)
            list.add(AppInfo(label, pkg, icon))
        }

        allApps = list.sortedBy { it.label.lowercase() }
        appAdapter.updateList(allApps)
        refreshHomeApps()
        binding.tvAppCount.text = "${allApps.size} Apps installed"
    }

    private fun filterApps(query: String) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) allApps else allApps.filter { it.label.lowercase().contains(q) }
        appAdapter.updateList(filtered)
    }

    private fun launchAppByPackage(pkg: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            try {
                startActivity(launchIntent)
            } catch (_: Exception) {
                Toast.makeText(this, "Unable to open app", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "App not found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchSafeIntent(intent: Intent, errorMsg: String) {
        openSystemIntent(intent, errorMsg)
    }

    private fun openSystemIntent(intent: Intent, errorMsg: String) {
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, errorMsg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun animateDockTap(view: View) {
        view.animate()
            .scaleX(0.78f)
            .scaleY(0.78f)
            .setDuration(65L)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(spring)
                    .start()
            }
            .start()
        triggerSoftHaptic(12L)
    }

    private fun triggerSoftHaptic(ms: Long) {
        val vibrator = getVibrator()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, 140))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(ms)
        }
    }

    private fun getVibrator(): Vibrator {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
        if (isTorchOn) {
            try {
                val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cameraManager.cameraIdList.firstOrNull() ?: return
                cameraManager.setTorchMode(id, false)
            } catch (_: Exception) {}
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            isQsOpen -> closeQuickSettings()
            isDrawerOpen -> closeDrawer()
        }
    }
}

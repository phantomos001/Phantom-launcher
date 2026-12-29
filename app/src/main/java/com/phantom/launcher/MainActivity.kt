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
    private var isReordering = false

    private var gestureStartX = 0f
    private var gestureStartY = 0f

    private val bouncy = OvershootInterpolator(2.2f)
    private val softBounce = OvershootInterpolator(1.35f)
    private val smooth = DecelerateInterpolator(1.6f)

    private val timeRunnable = object : Runnable {
        override fun run() {
            val now = Date()
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            val dateStr = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(now)
            binding.tvTime.text = timeStr
            binding.tvDate.text = dateStr
            binding.tvQsDate.text = dateStr
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.rvHomeApps.clipChildren = false
        binding.rvHomeApps.clipToPadding = false
        binding.rvApps.clipChildren = false
        binding.rvApps.clipToPadding = false

        loadPrefs()
        setupDrawer()
        setupHomeGridWithDragDrop()
        setupDrawerDropZone()
        setupDock()
        setupControlCenter()
        loadInstalledApps()
        playEntranceAnimations()

        handler.post(timeRunnable)
    }

    private fun playEntranceAnimations() {
        binding.clockCard.alpha = 0f
        binding.clockCard.scaleX = 0.8f
        binding.clockCard.scaleY = 0.8f
        binding.clockCard.translationY = -30f
        binding.clockCard.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(450L)
            .setInterpolator(bouncy)
            .start()

        binding.llDock.alpha = 0f
        binding.llDock.translationY = 70f
        binding.llDock.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(120L)
            .setDuration(430L)
            .setInterpolator(bouncy)
            .start()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (isReordering) {
            return super.dispatchTouchEvent(ev)
        }

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                gestureStartX = ev.x
                gestureStartY = ev.y
            }
            MotionEvent.ACTION_UP -> {
                if (isReordering) return super.dispatchTouchEvent(ev)

                val dx = ev.x - gestureStartX
                val dy = ev.y - gestureStartY
                val absDx = abs(dx)
                val absDy = abs(dy)

                if (absDy > absDx && absDy > 85f) {
                    if (!isQsOpen && !isDrawerOpen && dy > 85f) {
                        openControlCenter()
                        return true
                    }
                    if (isQsOpen && dy < -80f) {
                        closeControlCenter()
                        return true
                    }
                    if (!isDrawerOpen && !isQsOpen && dy < -85f) {
                        openDrawer()
                        return true
                    }
                    if (isDrawerOpen && dy > 85f) {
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
            onStartDrag = { app, view ->
                startAppDrag(app, view)
            }
        )
        binding.rvApps.layoutManager = GridLayoutManager(this, 4)
        binding.rvApps.adapter = appAdapter
        binding.rvApps.itemAnimator?.addDuration = 180L
        binding.rvApps.itemAnimator?.moveDuration = 180L

        binding.etSearch.setOnDragListener { _, _ -> true }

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

    private fun startAppDrag(app: AppInfo, view: View) {
        triggerSoftHaptic(20L)
        hideKeyboard()
        binding.etSearch.clearFocus()
        showDrawerDropZone()

        val data = ClipData.newIntent("phantom_pin", Intent())
        val shadow = View.DragShadowBuilder(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            view.startDragAndDrop(data, shadow, app, 0)
        } else {
            @Suppress("DEPRECATION")
            view.startDrag(data, shadow, app, 0)
        }
    }

    private fun setupDrawerDropZone() {
        binding.dropZoneDrawer.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    binding.dropZoneDrawer.animate()
                        .scaleX(1.08f).scaleY(1.08f)
                        .setDuration(120L).setInterpolator(bouncy).start()
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    binding.dropZoneDrawer.animate()
                        .scaleX(1f).scaleY(1f)
                        .setDuration(120L).start()
                    true
                }
                DragEvent.ACTION_DROP -> {
                    val app = event.localState as? AppInfo
                    if (app != null) {
                        pinAppToHome(app)
                        closeDrawer()
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    hideDrawerDropZone()
                    true
                }
                else -> true
            }
        }
    }

    private fun showDrawerDropZone() {
        binding.dropZoneDrawer.visibility = View.VISIBLE
        binding.dropZoneDrawer.alpha = 0f
        binding.dropZoneDrawer.scaleX = 0.7f
        binding.dropZoneDrawer.scaleY = 0.7f
        binding.dropZoneDrawer.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(240L).setInterpolator(bouncy).start()
    }

    private fun hideDrawerDropZone() {
        binding.dropZoneDrawer.animate()
            .alpha(0f).scaleX(0.85f).scaleY(0.85f)
            .setDuration(150L)
            .withEndAction { binding.dropZoneDrawer.visibility = View.GONE }
            .start()
    }

    private fun pinAppToHome(app: AppInfo) {
        if (!pinnedPackages.contains(app.packageName)) {
            pinnedPackages.add(app.packageName)
            savePinnedOrder(pinnedPackages)
        }
        refreshHomeApps()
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
            onOrderChanged = { order ->
                if (order.isNotEmpty()) savePinnedOrder(order)
            }
        )
        binding.rvHomeApps.layoutManager = GridLayoutManager(this, 4)
        binding.rvHomeApps.adapter = homeAppAdapter
        binding.rvHomeApps.itemAnimator?.addDuration = 200L
        binding.rvHomeApps.itemAnimator?.moveDuration = 200L
        binding.rvHomeApps.itemAnimator?.changeDuration = 180L

        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                homeAppAdapter.moveItem(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    isReordering = true
                    triggerSoftHaptic(18L)
                    viewHolder?.itemView?.animate()
                        ?.scaleX(1.12f)?.scaleY(1.12f)
                        ?.setDuration(120L)?.setInterpolator(bouncy)?.start()
                }
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                isReordering = false
                viewHolder.itemView.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(260L).setInterpolator(bouncy).start()
                homeAppAdapter.persistOrder()
            }
        })
        touchHelper.attachToRecyclerView(binding.rvHomeApps)
    }

    private fun refreshHomeApps() {
        val pkgSet = pinnedPackages.toSet()
        val list = if (pkgSet.isNotEmpty()) {
            allApps.filter { pkgSet.contains(it.packageName) }
        } else {
            allApps.take(8)
        }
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                },
                "Wi-Fi panel unavailable"
            )
        }

        binding.tileBluetooth.setOnClickListener {
            bounceTile(it)
            openSystemIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth unavailable")
        }

        binding.tileFlashlight.setOnClickListener {
            bounceTile(it)
            toggleFlashlight()
        }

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
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val brightness = (progress / 100f).coerceIn(0.02f, 1f)
                    window.attributes = window.attributes.apply {
                        screenBrightness = brightness
                    }
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                triggerSoftHaptic(12L)
            }
        })

        binding.btnNotifAccess.setOnClickListener {
            bounceTile(it)
            openSystemIntent(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "Notification access unavailable"
            )
        }

        binding.btnSystemShade.setOnClickListener {
            bounceTile(it)
            expandNativeStatusBar()
        }
    }

    private fun openControlCenter() {
        if (isQsOpen) return
        isQsOpen = true
        populateNotifications()
        val h = resources.displayMetrics.heightPixels.toFloat()

        binding.qsContainer.visibility = View.VISIBLE
        binding.qsContainer.alpha = 0f
        binding.qsContainer.translationY = -h * 0.75f
        binding.qsContainer.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(360L)
            .setInterpolator(softBounce)
            .start()

        binding.homeContainer.animate()
            .scaleX(0.92f).scaleY(0.92f).alpha(0.55f)
            .setDuration(300L).setInterpolator(softBounce).start()

        triggerSoftHaptic(18L)
    }

    private fun closeControlCenter() {
        if (!isQsOpen) return
        isQsOpen = false
        val h = resources.displayMetrics.heightPixels.toFloat()

        binding.qsContainer.animate()
            .alpha(0f)
            .translationY(-h * 0.75f)
            .setDuration(250L)
            .setInterpolator(smooth)
            .withEndAction { binding.qsContainer.visibility = View.GONE }
            .start()

        binding.homeContainer.animate()
            .scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(300L).setInterpolator(softBounce).start()

        triggerSoftHaptic(12L)
    }

    private fun populateNotifications() {
        binding.llNotifications.removeAllViews()

        val listener = PhantomNotificationListener.instance
        var count = 0
        if (listener != null) {
            try {
                val active = listener.activeNotifications
                if (active != null) {
                    for (sbn in active.take(6)) {
                        val extras = sbn.notification.extras
                        val title = extras.getCharSequence("android.title")?.toString() ?: "Notification"
                        val text = extras.getCharSequence("android.text")?.toString()
                            ?: sbn.packageName
                        addNotificationCard(title, text)
                        count++
                    }
                }
            } catch (_: Exception) {}
        }

        if (count == 0) {
            addNotificationCard(
                "Phantom Control Center",
                "Pull down anytime for Realme-style quick toggles & brightness."
            )
            addNotificationCard(
                "Battery & System",
                "ColorOS smooth mode active • All services normal"
            )
            addNotificationCard(
                "Tip: Drag & Drop",
                "Long-press an app in Drawer and drop on top bar to pin on Home."
            )
        }
    }

    private fun addNotificationCard(title: String, body: String) {
        val ctx = this
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(32, 24, 32, 24)
            background = getDrawable(R.drawable.bg_notif_card)
        }

        val tvTitle = TextView(ctx).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val tvBody = TextView(ctx).apply {
            text = body
            setTextColor(0xCCFFFFFF.toInt())
            textSize = 12f
            setPadding(0, 6, 0, 0)
        }

        card.addView(tvTitle)
        card.addView(tvBody)

        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 18
        }
        card.layoutParams = lp
        binding.llNotifications.addView(card)
    }

    private fun bounceTile(view: View) {
        view.animate()
            .scaleX(0.82f).scaleY(0.82f)
            .setDuration(70L)
            .withEndAction {
                view.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(240L)
                    .setInterpolator(bouncy).start()
            }
            .start()
        triggerSoftHaptic(14L)
    }

    private fun toggleFlashlight() {
        try {
            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return

            isTorchOn = !isTorchOn
            cameraManager.setTorchMode

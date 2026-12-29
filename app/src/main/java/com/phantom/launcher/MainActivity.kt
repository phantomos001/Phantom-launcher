package com.phantom.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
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
    private val handler = Handler(Looper.getMainLooper())
    private var allApps: List<AppInfo> = emptyList()
    private var isDrawerOpen = false

    private var gestureStartX = 0f
    private var gestureStartY = 0f
    private var isSwiping = false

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

        setupDrawer()
        setupDock()
        loadInstalledApps()
        playEntranceAnimations()

        handler.post(timeRunnable)
    }

    private fun playEntranceAnimations() {
        // Clock widget drops in with spring
        binding.clockCard.alpha = 0f
        binding.clockCard.translationY = -50f
        binding.clockCard.scaleX = 0.9f
        binding.clockCard.scaleY = 0.9f
        binding.clockCard.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(80L)
            .setDuration(450L)
            .setInterpolator(spring)
            .start()

        // Dock rises up
        binding.llDock.alpha = 0f
        binding.llDock.translationY = 90f
        binding.llDock.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(160L)
            .setDuration(420L)
            .setInterpolator(spring)
            .start()

        // Swipe hint gentle pulse
        binding.tvSwipeHint.animate()
            .alpha(0.4f)
            .setStartDelay(700L)
            .setDuration(900L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                gestureStartX = ev.x
                gestureStartY = ev.y
                isSwiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - gestureStartX
                val dy = ev.y - gestureStartY
                if (abs(dy) > 60f && abs(dy) > abs(dx)) {
                    isSwiping = true
                }
            }
            MotionEvent.ACTION_UP -> {
                val dx = ev.x - gestureStartX
                val dy = ev.y - gestureStartY
                val absDx = abs(dx)
                val absDy = abs(dy)

                if (absDy > absDx && absDy > 95f) {
                    if (!isDrawerOpen && dy < -95f) {
                        openDrawer()
                        isSwiping = false
                        return true
                    } else if (isDrawerOpen && dy > 95f) {
                        if (!binding.rvApps.canScrollVertically(-1)) {
                            closeDrawer()
                            isSwiping = false
                            return true
                        }
                    }
                }

                if (isSwiping) {
                    isSwiping = false
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> isSwiping = false
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun setupDrawer() {
        appAdapter = AppAdapter(emptyList()) { app ->
            triggerSoftHaptic(14L)
            launchAppByPackage(app.packageName)
        }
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

        // iOS / ColorOS parallax home scale-down
        binding.homeContainer.animate()
            .scaleX(0.90f)
            .scaleY(0.90f)
            .alpha(0.45f)
            .translationY(-24f)
            .setDuration(300L)
            .setInterpolator(smooth)
            .start()

        // Re-trigger staggered app grid entrance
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
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (isDrawerOpen) {
            closeDrawer()
        }
    }
}

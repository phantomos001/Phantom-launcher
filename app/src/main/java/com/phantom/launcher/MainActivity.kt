package com.phantom.launcher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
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

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var appAdapter: AppAdapter
    private val handler = Handler(Looper.getMainLooper())
    private var allApps: List<AppInfo> = emptyList()
    private var isDarkPowerOn = false
    private var isDrawerOpen = false
    private var touchStartY = 0f
    private var pulseAnimator: ObjectAnimator? = null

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
        setupGestures()
        setupDarkPowerMode()
        loadInstalledApps()

        // Clock entrance animation
        binding.tvTime.alpha = 0f
        binding.tvTime.translationY = -30f
        binding.tvTime.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(500)
            .setInterpolator(DecelerateInterpolator())
            .start()

        handler.post(timeRunnable)
    }

    private fun setupDrawer() {
        appAdapter = AppAdapter(emptyList()) { app, _ ->
            launchAppByPackage(app.packageName)
        }
        binding.rvApps.layoutManager = GridLayoutManager(this, 4)
        binding.rvApps.adapter = appAdapter
        binding.rvApps.itemAnimator?.addDuration = 180L

        binding.btnCloseDrawer.setOnClickListener { closeDrawer() }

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

    private fun setupGestures() {
        binding.homeContainer.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartY = event.y
                    false
                }
                MotionEvent.ACTION_UP -> {
                    val deltaY = touchStartY - event.y
                    if (deltaY > 90f) {
                        openDrawer()
                        true
                    } else false
                }
                else -> false
            }
        }

        binding.drawerContainer.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartY = event.y
                    false
                }
                MotionEvent.ACTION_UP -> {
                    val deltaY = event.y - touchStartY
                    if (deltaY > 100f) {
                        closeDrawer()
                        true
                    } else false
                }
                else -> false
            }
        }
    }

    private fun setupDarkPowerMode() {
        binding.btnDarkPower.setOnClickListener {
            isDarkPowerOn = !isDarkPowerOn
            if (isDarkPowerOn) {
                binding.btnDarkPower.text = "DARK POWER ACTIVE"
                binding.tvPowerBanner.visibility = View.VISIBLE
                binding.tvPowerBanner.alpha = 0f
                binding.tvPowerBanner.scaleX = 0.7f
                binding.tvPowerBanner.scaleY = 0.7f
                binding.tvPowerBanner.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(280)
                    .setInterpolator(OvershootInterpolator())
                    .start()

                startPowerPulse()
                triggerGamingHaptic()
            } else {
                binding.btnDarkPower.text = "DARK POWER MODE"
                binding.tvPowerBanner.visibility = View.GONE
                pulseAnimator?.cancel()
                pulseAnimator = null
                binding.powerOverlay.alpha = 1f
                binding.powerOverlay.setBackgroundColor(Color.TRANSPARENT)
                triggerShortHaptic(40L)
            }

            binding.btnDarkPower.animate()
                .scaleX(0.92f).scaleY(0.92f).setDuration(70)
                .withEndAction {
                    binding.btnDarkPower.animate()
                        .scaleX(1f).scaleY(1f).setDuration(140)
                        .setInterpolator(OvershootInterpolator())
                        .start()
                }.start()
        }
    }

    private fun startPowerPulse() {
        pulseAnimator?.cancel()
        binding.powerOverlay.setBackgroundColor(Color.argb(45, 255, 59, 48))
        binding.powerOverlay.alpha = 0.4f

        pulseAnimator = ObjectAnimator.ofFloat(
            binding.powerOverlay,
            View.ALPHA,
            0.4f,
            1f
        ).apply {
            duration = 550L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun openDrawer() {
        if (isDrawerOpen) return
        isDrawerOpen = true
        binding.drawerContainer.visibility = View.VISIBLE
        binding.drawerContainer.alpha = 0f
        binding.drawerContainer.translationY = 140f
        binding.drawerContainer.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(260)
            .setInterpolator(DecelerateInterpolator())
            .start()
        triggerShortHaptic(25L)
    }

    private fun closeDrawer() {
        if (!isDrawerOpen) return
        isDrawerOpen = false
        binding.drawerContainer.animate()
            .alpha(0f)
            .translationY(140f)
            .setDuration(200)
            .withEndAction {
                binding.drawerContainer.visibility = View.GONE
                binding.etSearch.setText("")
            }
            .start()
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
        val filtered = if (q.isEmpty()) {
            allApps
        } else {
            allApps.filter { it.label.lowercase().contains(q) }
        }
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
            .scaleX(0.8f).scaleY(0.8f).setDuration(60)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            .start()
        triggerShortHaptic(18L)
    }

    private fun triggerGamingHaptic() {
        val vibrator = getVibrator()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 50, 35, 110), -1)
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(140L)
        }
    }

    private fun triggerShortHaptic(ms: Long) {
        val vibrator = getVibrator()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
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
        pulseAnimator?.cancel()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (isDrawerOpen) {
            closeDrawer()
        }
        // Otherwise stay on home
    }
}

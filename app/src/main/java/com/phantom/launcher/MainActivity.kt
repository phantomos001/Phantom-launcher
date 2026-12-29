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
            else ->

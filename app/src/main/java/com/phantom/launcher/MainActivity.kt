package com.phantom.launcher

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.phantom.launcher.databinding.ActivityMainBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val handler = Handler(Looper.getMainLooper())
    private var isDarkPowerOn = false

    private val timeRunnable = object : Runnable {
        override fun run() {
            val now = Date()
            val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
            val dateFormat = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())
            binding.tvTime.text = timeFormat.format(now)
            binding.tvDate.text = dateFormat.format(now)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        handler.post(timeRunnable)

        binding.btnDarkPower.setOnClickListener {
            toggleDarkPowerMode()
        }
    }

    private fun toggleDarkPowerMode() {
        isDarkPowerOn = !isDarkPowerOn
        triggerHaptic(if (isDarkPowerOn) 90L else 40L)

        if (isDarkPowerOn) {
            binding.btnDarkPower.text = "DARK POWER ACTIVE"
            binding.tvPowerBanner.visibility = View.VISIBLE
            binding.root.setBackgroundColor(0x22000000)
        } else {
            binding.btnDarkPower.text = "DARK POWER MODE"
            binding.tvPowerBanner.visibility = View.GONE
            binding.root.setBackgroundColor(0x00000000)
        }
    }

    private fun triggerHaptic(durationMs: Long) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(durationMs)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Launcher back button disabled
    }
}

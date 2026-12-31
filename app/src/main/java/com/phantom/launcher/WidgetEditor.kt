package com.phantom.launcher

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

object WidgetEditor {

    private val colors = intArrayOf(
        0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFD54F.toInt(),
        0xFF4FC3F7.toInt(), 0xFFAED581.toInt(), 0xFFF48FB1.toInt()
    )

    private fun dp(ctx: Context, v: Int): Int =
        (v * ctx.resources.displayMetrics.density).toInt()

    private fun sheet(ctx: Context, title: String): Pair<Dialog, LinearLayout> {
        val dialog = Dialog(ctx)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(
                    dp(ctx, 28).toFloat(), dp(ctx, 28).toFloat(),
                    dp(ctx, 28).toFloat(), dp(ctx, 28).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(0xF21C1C22.toInt())
            }
            setPadding(dp(ctx, 22), dp(ctx, 14), dp(ctx, 22), dp(ctx, 26))
        }
        val handle = View(ctx).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 3).toFloat()
                setColor(0x66FFFFFF)
            }
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 5)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 16)
            }
        }
        root.addView(handle)
        root.addView(TextView(ctx).apply {
            text = title
            textSize = 19f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.35f)
        }
        return dialog to root
    }

    private fun label(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 14f
        setTextColor(0xB3FFFFFF.toInt())
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(ctx, 18); bottomMargin = dp(ctx, 6) }
    }

    private fun switchRow(
        ctx: Context, root: LinearLayout, text: String,
        checked: Boolean, onToggle: (Boolean) -> Unit
    ) {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 10) }
        }
        row.addView(TextView(ctx).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(Switch(ctx).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onToggle(v) }
        })
        root.addView(row)
    }

    fun showClock(ctx: Context, onChanged: () -> Unit) {
        val (dialog, root) = sheet(ctx, "Time widget  •  Page ${WidgetPrefs.currentPage + 1}")

        val sizeLabel = label(ctx, "Size  ${WidgetPrefs.clockSize.toInt()}")
        root.addView(sizeLabel)
        root.addView(SeekBar(ctx).apply {
            max = 44
            progress = (WidgetPrefs.clockSize - 28f).toInt().coerceIn(0, 44)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    WidgetPrefs.clockSize = 28f + v
                    sizeLabel.text = "Size  ${WidgetPrefs.clockSize.toInt()}"
                    WidgetPrefs.save(ctx)
                    onChanged()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        root.addView(label(ctx, "Color"))
        val colorRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (c in colors) {
            colorRow.addView(View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                    if (c == WidgetPrefs.clockColor) setStroke(dp(ctx, 3), 0xFF4FC3F7.toInt())
                    else setStroke(dp(ctx, 1), 0x55FFFFFF)
                }
                layoutParams = LinearLayout.LayoutParams(dp(ctx, 38), dp(ctx, 38)).apply {
                    marginEnd = dp(ctx, 12)
                }
                setOnClickListener {
                    WidgetPrefs.clockColor = c
                    WidgetPrefs.save(ctx)
                    onChanged()
                    dialog.dismiss()
                    showClock(ctx, onChanged)
                }
            })
        }
        root.addView(colorRow)

        switchRow(ctx, root, "Date dikhao", WidgetPrefs.showDate) {
            WidgetPrefs.showDate = it; WidgetPrefs.save(ctx); onChanged()
        }
        switchRow(ctx, root, "Battery dikhao", WidgetPrefs.showBattery) {
            WidgetPrefs.showBattery = it; WidgetPrefs.save(ctx); onChanged()
        }
        switchRow(ctx, root, "Seconds dikhao", WidgetPrefs.showSeconds) {
            WidgetPrefs.showSeconds = it; WidgetPrefs.save(ctx); onChanged()
        }
        switchRow(ctx, root, "24-hour format", WidgetPrefs.use24Hour) {
            WidgetPrefs.use24Hour = it; WidgetPrefs.save(ctx); onChanged()
        }
        switchRow(ctx, root, "Is page pe time widget", WidgetPrefs.showClock) {
            WidgetPrefs.showClock = it; WidgetPrefs.save(ctx); onChanged()
        }
        dialog.show()
    }
    
    fun showSearch(ctx: Context, onChanged: () -> Unit) {
        val (dialog, root) = sheet(ctx, "Search bar  •  Page ${WidgetPrefs.currentPage + 1}")
        switchRow(ctx, root, "Is page pe search bar dikhao", WidgetPrefs.showSearch) {
            WidgetPrefs.showSearch = it; WidgetPrefs.save(ctx); onChanged()
        }
        root.addView(label(ctx, "Band karne se sirf is page se gayab hoga, dusre page pe rahega."))
        dialog.show()
    }

    fun showPages(ctx: Context, onChanged: () -> Unit) {
        val (dialog, root) = sheet(ctx, "Home pages")
        val countLabel = label(ctx, "Pages  ${WidgetPrefs.pageCount}")
        root.addView(countLabel)
        root.addView(SeekBar(ctx).apply {
            max = 4
            progress = (WidgetPrefs.pageCount - 1).coerceIn(0, 4)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    WidgetPrefs.pageCount = v + 1
                    countLabel.text = "Pages  ${WidgetPrefs.pageCount}"
                    WidgetPrefs.save(ctx)
                    onChanged()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        root.addView(label(ctx, "Har page ke app aur widget alag rahenge."))
        dialog.show()
    }

    fun show(ctx: Context, onChanged: () -> Unit) = showClock(ctx, onChanged)
}

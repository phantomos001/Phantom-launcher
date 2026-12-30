    private fun showAppContextMenu(app: AppInfo) {
        dismissAppContextMenu()
        haptic(18L)
        val dim = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(90, 0, 0, 0))
            alpha = 0f
            setOnClickListener { dismissAppContextMenu() }
        }
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.argb(235, 38, 38, 44))
            }
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dp(16).toFloat()
            alpha = 0f; scaleX = 0.92f; scaleY = 0.92f
        }
        fun menuRow(icon: String, label: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(16), dp(12))
                background = GradientDrawable().apply { cornerRadius = dp(14).toFloat() }
                isClickable = true; isFocusable = true
            }
            val tvIcon = TextView(this).apply {
                text = icon; textSize = 17f; setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(dp(34), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val tvLabel = TextView(this).apply {
                text = label; textSize = 16f; setTextColor(Color.WHITE)
            }
            row.addView(tvIcon); row.addView(tvLabel)
            row.setOnClickListener { haptic(12L); dismissAppContextMenu(); action() }
            menu.addView(row, LinearLayout.LayoutParams(dp(240), LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        menuRow("ℹ️", "App Info") {
            openIntent(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), "Unable to open")
        }
        menuRow("🗑️", "Remove from Home") {
            Toast.makeText(this, "${app.label} removed from Home", Toast.LENGTH_SHORT).show()
        }
        menuRow("❌", "Uninstall") {
            openIntent(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")), "Unable to uninstall")
        }
        dim.addView(menu, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        b.root.addView(dim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        contextMenuView = dim
        dim.animate().alpha(1f).setDuration(160L).setInterpolator(iosEase).start()
        menu.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220L).setInterpolator(softSpring).start()
    }

private fun createItemView(app: AppInfo, col: Int, row: Int): CanvasItem {
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        clipChildren = false; clipToPadding = false
        setPadding(dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt(), dp(2f).toInt())
    }
    val card = MaterialCardView(context).apply {
        radius = dp(17f); cardElevation = dp(5f)
        setCardBackgroundColor(0x22FFFFFF)
        strokeWidth = dp(1f).toInt(); strokeColor = 0x3DFFFFFF
    }
    val iv = ImageView(context).apply {
        setImageDrawable(app.icon)
        scaleType = ImageView.ScaleType.FIT_CENTER
        scaleX = 1f; scaleY = 1f
        val pad = dp(5f).toInt()
        setPadding(pad, pad, pad, pad)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }
    card.addView(iv)
    card.layoutParams = LinearLayout.LayoutParams(dp(54f).toInt(), dp(54f).toInt())
    val tv = TextView(context).apply {
        text = app.label; setTextColor(Color.WHITE); textSize = 10.5f; gravity = Gravity.CENTER
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        setShadowLayer(4f, 0f, 2f, 0x99000000.toInt())
        layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f).toInt() }
    }
    root.addView(card); root.addView(tv)
    return CanvasItem(app, col, row, root, card)
}

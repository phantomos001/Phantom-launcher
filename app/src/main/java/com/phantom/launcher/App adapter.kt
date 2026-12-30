package com.phantom.launcher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import androidx.recyclerview.widget.RecyclerView
import com.phantom.launcher.databinding.ItemAppBinding

class AppAdapter(
    private var apps: List<AppInfo>,
    private val onAppClick: (AppInfo) -> Unit,
    private val onStartDrag: (AppInfo, View) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {
    private val softSpring = PathInterpolator(0.34f, 1.56f, 0.64f, 1f)
    private val bubblePop = OvershootInterpolator(2.4f)
    private val iosEase = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    class VH(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        parent.clipChildren = false
        return VH(ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val app = apps[position]
        val card = h.binding.iconCard
        val iv = h.binding.ivAppIcon
        h.binding.tvAppLabel.text = app.label

        iv.setImageDrawable(app.icon)
        iv.scaleX = 1f; iv.scaleY = 1f

        // 🫧 Scroll Bubble Ripple Animation
        card.animate().cancel()
        h.binding.root.alpha = 1f
        card.scaleX = 0.80f; card.scaleY = 0.80f
        val rippleDelay = (position % 4) * 22L
        card.animate()
            .scaleX(1.06f).scaleY(1.06f)
            .setStartDelay(rippleDelay)
            .setDuration(160L).setInterpolator(bubblePop)
            .withEndAction {
                card.animate().scaleX(1f).scaleY(1f).setDuration(130L).setInterpolator(softSpring).start()
            }.start()

        // ✨ App Open Pulse (ColorOS style: press → launch → soft restore)
        card.setOnClickListener { v ->
            v.animate().cancel()
            v.animate()
                .scaleX(0.82f).scaleY(0.82f)
                .setDuration(85L).setInterpolator(iosEase)
                .withEndAction {
                    onAppClick(app)
                    v.postDelayed({
                        v.animate().scaleX(1f).scaleY(1f).setDuration(230L).setInterpolator(softSpring).start()
                    }, 160L)
                }.start()
        }

        card.setOnLongClickListener { v ->
            v.animate().cancel()
            v.animate().scaleX(1.12f).scaleY(1.12f).rotation(-2f)
                .setDuration(120L).setInterpolator(bubblePop)
                .withEndAction {
                    v.animate().scaleX(1f).scaleY(1f).rotation(0f)
                        .setStartDelay(120L).setDuration(180L).setInterpolator(bubblePop).start()
                }.start()
            onStartDrag(app, v)
            true
        }
    }

    override fun getItemCount() = apps.size

    fun updateList(newList: List<AppInfo>, withEntrance: Boolean = false) {
        apps = newList
        notifyDataSetChanged()
    }

    fun playEntrance() {}
}

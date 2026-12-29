package com.phantom.launcher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import androidx.recyclerview.widget.RecyclerView
import com.phantom.launcher.databinding.ItemAppBinding

class AppAdapter(
    private var apps: List<AppInfo>,
    private val onAppClick: (AppInfo) -> Unit,
    private val onStartDrag: (AppInfo, View) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {
    private val bouncy = OvershootInterpolator(2.0f)
    private var animateEntrance = false

    class VH(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        parent.clipChildren = false
        return VH(ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    fun playEntrance() { animateEntrance = true; notifyItemRangeChanged(0, itemCount) }

    override fun onBindViewHolder(h: VH, position: Int) {
        val app = apps[position]
        h.binding.ivAppIcon.setImageDrawable(app.icon)
        h.binding.tvAppLabel.text = app.label
        val root = h.binding.root
        val card = h.binding.iconCard
        root.animate().cancel(); card.animate().cancel()
        if (animateEntrance) {
            root.alpha = 0f; root.scaleX = 0.78f; root.scaleY = 0.78f; root.translationY = 22f
            root.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setStartDelay((position % 10) * 16L).setDuration(280L).setInterpolator(bouncy).start()
        } else {
            root.alpha = 1f; root.scaleX = 1f; root.scaleY = 1f; root.translationY = 0f
        }
        card.setOnClickListener { v ->
            v.animate().scaleX(0.82f).scaleY(0.82f).setDuration(60L).withEndAction {
                v.animate().scaleX(1f).scaleY(1f).setDuration(230L).setInterpolator(bouncy).start()
                onAppClick(app)
            }.start()
        }
        card.setOnLongClickListener { v ->
            v.animate().scaleX(1.15f).scaleY(1.15f).rotation(-2f).setDuration(110L).setInterpolator(bouncy).withEndAction {
                v.animate().scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(120L).setDuration(180L).start()
            }.start()
            onStartDrag(app, v)
            true
        }
    }

    override fun getItemCount() = apps.size
    fun updateList(newList: List<AppInfo>, withEntrance: Boolean = false) {
        apps = newList; animateEntrance = withEntrance; notifyDataSetChanged()
    }
}

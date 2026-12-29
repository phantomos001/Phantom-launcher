package com.phantom.launcher

import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.AdaptiveIconDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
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
    private val bouncy = OvershootInterpolator(1.3f)

    class VH(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    private fun dp(v: Float, vh: RecyclerView.ViewHolder): Float =
        v * vh.itemView.context.resources.displayMetrics.density

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        parent.clipChildren = false
        return VH(ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val app = apps[position]
        val card = h.binding.iconCard
        val iv = h.binding.ivAppIcon
        h.binding.tvAppLabel.text = app.label

        card.setCardBackgroundColor(Color.TRANSPARENT)
        card.strokeWidth = 0
        card.cardElevation = 0f
        card.radius = dp(18f, h)
        card.clipToOutline = true
        val r = dp(18f, h)
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, r)
            }
        }

        iv.setImageDrawable(app.icon)
        val adaptive = app.icon is AdaptiveIconDrawable
        iv.scaleX = if (adaptive) 1.38f else 1f
        iv.scaleY = if (adaptive) 1.38f else 1f

        card.setOnClickListener { v ->
            v.animate().cancel()
            v.animate().scaleX(0.90f).scaleY(0.90f).setDuration(90L)
                .withEndAction {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(210L).setInterpolator(softSpring).start()
                    onAppClick(app)
                }.start()
        }

        card.setOnLongClickListener { v ->
            v.animate().cancel()
            v.animate().scaleX(1.10f).scaleY(1.10f).alpha(0.92f)
                .setDuration(130L).setInterpolator(bouncy)
                .withEndAction {
                    v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .setStartDelay(120L).setDuration(180L).setInterpolator(bouncy).start()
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

    fun playEntrance() {
        // entrance handled by container to avoid flicker on fast swipe
    }
}

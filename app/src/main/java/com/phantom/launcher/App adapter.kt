package com.phantom.launcher

import android.content.ClipData
import android.os.Build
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
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    private val spring = OvershootInterpolator(1.15f)

    inner class AppViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = apps[position]
        holder.binding.ivAppIcon.setImageDrawable(app.icon)
        holder.binding.tvAppLabel.text = app.label

        val root = holder.binding.root
        root.alpha = 0f
        root.translationY = 42f
        root.scaleX = 0.85f
        root.scaleY = 0.85f
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay((position % 12) * 20L)
            .setDuration(260L)
            .setInterpolator(spring)
            .start()

        val card = holder.binding.iconCard

        card.setOnClickListener {
            card.animate()
                .scaleX(0.80f)
                .scaleY(0.80f)
                .setDuration(75L)
                .withEndAction {
                    card.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(190L)
                        .setInterpolator(spring)
                        .start()
                    onAppClick(app)
                }
                .start()
        }

        // Long-press: Lift & start Drag-and-Drop (NO auto-pin)
        card.setOnLongClickListener { view ->
            view.animate()
                .scaleX(1.12f)
                .scaleY(1.12f)
                .setDuration(110L)
                .setInterpolator(spring)
                .withEndAction {
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(160L)
                        .start()
                }
                .start()

            onStartDrag(app, view)
            true
        }
    }

    override fun getItemCount(): Int = apps.size

    fun updateList(newList: List<AppInfo>) {
        apps = newList
        notifyDataSetChanged()
    }
}

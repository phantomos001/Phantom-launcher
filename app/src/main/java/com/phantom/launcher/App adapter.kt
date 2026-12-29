package com.phantom.launcher

import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import androidx.recyclerview.widget.RecyclerView
import com.phantom.launcher.databinding.ItemAppBinding

class AppAdapter(
    private var apps: List<AppInfo>,
    private val onAppClick: (AppInfo) -> Unit,
    private val onAppLongClick: (AppInfo) -> Unit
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
        root.translationY = 46f
        root.scaleX = 0.84f
        root.scaleY = 0.84f
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay((position % 12) * 22L)
            .setDuration(280L)
            .setInterpolator(spring)
            .start()

        holder.binding.iconCard.setOnClickListener { card ->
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

        holder.binding.iconCard.setOnLongClickListener { card ->
            card.animate()
                .scaleX(0.85f)
                .scaleY(0.85f)
                .setDuration(80L)
                .withEndAction {
                    card.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180L)
                        .setInterpolator(spring)
                        .start()
                    onAppLongClick(app)
                }
                .start()
            true
        }
    }

    override fun getItemCount(): Int = apps.size

    fun updateList(newList: List<AppInfo>) {
        apps = newList
        notifyDataSetChanged()
    }
}

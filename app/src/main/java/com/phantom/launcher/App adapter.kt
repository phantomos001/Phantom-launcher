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
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    private val bouncySpring = OvershootInterpolator(2.2f)

    inner class AppViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        parent.clipChildren = false
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = apps[position]
        holder.binding.ivAppIcon.setImageDrawable(app.icon)
        holder.binding.tvAppLabel.text = app.label

        val root = holder.binding.root
        root.alpha = 0f
        root.scaleX = 0.55f
        root.scaleY = 0.55f
        root.translationY = 30f
        root.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setStartDelay((position % 12) * 18L)
            .setDuration(320L)
            .setInterpolator(bouncySpring)
            .start()

        val card = holder.binding.iconCard

        card.setOnClickListener {
            card.animate()
                .scaleX(0.72f)
                .scaleY(0.72f)
                .translationY(6f)
                .setDuration(70L)
                .withEndAction {
                    card.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationY(0f)
                        .setDuration(260L)
                        .setInterpolator(bouncySpring)
                        .start()
                    onAppClick(app)
                }
                .start()
        }

        card.setOnLongClickListener { view ->
            view.animate()
                .scaleX(1.18f)
                .scaleY(1.18f)
                .rotation(-3f)
                .setDuration(130L)
                .setInterpolator(bouncySpring)
                .withEndAction {
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .rotation(0f)
                        .setDuration(180L)
                        .setInterpolator(bouncySpring)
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

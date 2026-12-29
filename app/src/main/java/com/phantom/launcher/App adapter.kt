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

    private val bouncySpring = OvershootInterpolator(1.8f)
    private var animateEntrance = false

    inner class AppViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        parent.clipChildren = false
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppViewHolder(binding)
    }

    fun playEntrance() {
        animateEntrance = true
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = apps[position]
        holder.binding.ivAppIcon.setImageDrawable(app.icon)
        holder.binding.tvAppLabel.text = app.label

        val root = holder.binding.root
        val card = holder.binding.iconCard

        root.animate().cancel()
        card.animate().cancel()

        if (animateEntrance) {
            root.alpha = 0f
            root.scaleX = 0.72f
            root.scaleY = 0.72f
            root.translationY = 26f
            root.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setStartDelay((position % 12) * 18L)
                .setDuration(300L)
                .setInterpolator(bouncySpring)
                .start()
        } else {
            root.alpha = 1f
            root.scaleX = 1f
            root.scaleY = 1f
            root.translationY = 0f
        }

        card.setOnClickListener {
            card.animate()
                .scaleX(0.76f)
                .scaleY(0.76f)
                .setDuration(65L)
                .withEndAction {
                    card.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(240L)
                        .setInterpolator(bouncySpring)
                        .start()
                    onAppClick(app)
                }
                .start()
        }

        card.setOnLongClickListener { view ->
            view.animate()
                .scaleX(1.16f)
                .scaleY(1.16f)
                .rotation(-3f)
                .setDuration(120L)
                .setInterpolator(bouncySpring)
                .withEndAction {
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .rotation(0f)
                        .setDuration(170L)
                        .setInterpolator(bouncySpring)
                        .start()
                }
                .start()

            onStartDrag(app, view)
            true
        }
    }

    override fun getItemCount(): Int = apps.size

    fun updateList(newList: List<AppInfo>, withEntrance: Boolean = false) {
        apps = newList
        animateEntrance = withEntrance
        notifyDataSetChanged()
    }
}

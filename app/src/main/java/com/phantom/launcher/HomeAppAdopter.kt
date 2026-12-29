package com.phantom.launcher

import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import androidx.recyclerview.widget.RecyclerView
import com.phantom.launcher.databinding.ItemHomeAppBinding

class HomeAppAdapter(
    private var apps: MutableList<AppInfo>,
    private val onAppClick: (AppInfo) -> Unit,
    private val onOrderChanged: (List<String>) -> Unit
) : RecyclerView.Adapter<HomeAppAdapter.HomeAppViewHolder>() {

    private val bouncySpring = OvershootInterpolator(2.2f)

    inner class HomeAppViewHolder(val binding: ItemHomeAppBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HomeAppViewHolder {
        parent.clipChildren = false
        val binding = ItemHomeAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return HomeAppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: HomeAppViewHolder, position: Int) {
        val app = apps[position]
        holder.binding.ivHomeAppIcon.setImageDrawable(app.icon)
        holder.binding.tvHomeAppLabel.text = app.label

        val root = holder.binding.root
        root.alpha = 0f
        root.scaleX = 0.45f
        root.scaleY = 0.45f
        root.translationY = 28f
        root.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setStartDelay((position % 8) * 22L)
            .setDuration(340L)
            .setInterpolator(bouncySpring)
            .start()

        val card = holder.binding.homeIconCard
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
    }

    override fun getItemCount(): Int = apps.size

    fun updateList(newList: List<AppInfo>) {
        apps = newList.toMutableList()
        notifyDataSetChanged()
    }

    fun moveItem(from: Int, to: Int) {
        if (from < 0 || to < 0 || from >= apps.size || to >= apps.size) return
        val moved = apps.removeAt(from)
        apps.add(to, moved)
        notifyItemMoved(from, to)
    }

    fun currentPackages(): List<String> = apps.map { it.packageName }

    fun persistOrder() {
        onOrderChanged(currentPackages())
    }
}

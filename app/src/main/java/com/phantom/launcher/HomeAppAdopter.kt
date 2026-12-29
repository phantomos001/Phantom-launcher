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

    private val spring = OvershootInterpolator(1.15f)

    inner class HomeAppViewHolder(val binding: ItemHomeAppBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HomeAppViewHolder {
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
        root.translationY = 30f
        root.scaleX = 0.88f
        root.scaleY = 0.88f
        root.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay((position % 8) * 24L)
            .setDuration(240L)
            .setInterpolator(spring)
            .start()

        holder.binding.homeIconCard.setOnClickListener { card ->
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

    fun removeAt(position: Int): AppInfo? {
        if (position < 0 || position >= apps.size) return null
        val removed = apps.removeAt(position)
        notifyItemRemoved(position)
        return removed
    }

    fun currentPackages(): List<String> = apps.map { it.packageName }

    fun persistOrder() {
        onOrderChanged(currentPackages())
    }
}

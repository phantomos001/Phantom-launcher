package com.phantom.launcher

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.phantom.launcher.databinding.ItemAppBinding

class AppAdapter(
    private var apps: List<AppInfo>,
    private val onAppClick: (AppInfo, View) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    inner class AppViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val app = apps[position]
        holder.binding.ivAppIcon.setImageDrawable(app.icon)
        holder.binding.tvAppLabel.text = app.label

        holder.binding.root.setOnClickListener { view ->
            view.animate()
                .scaleX(0.82f)
                .scaleY(0.82f)
                .setDuration(70)
                .withEndAction {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                    onAppClick(app, view)
                }
                .start()
        }
    }

    override fun getItemCount(): Int = apps.size

    fun updateList(newList: List<AppInfo>) {
        apps = newList
        notifyDataSetChanged()
    }
}

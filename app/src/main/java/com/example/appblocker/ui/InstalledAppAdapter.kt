package com.example.appblocker.ui

import android.content.pm.ApplicationInfo
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.appblocker.databinding.ItemInstalledAppBinding

data class AppItem(
    val packageName: String,
    val label: String,
    val isBlocked: Boolean,
    val appInfo: ApplicationInfo
)

class InstalledAppAdapter(
    private val onToggle: (AppItem, Boolean) -> Unit
) : ListAdapter<AppItem, InstalledAppAdapter.ViewHolder>(DIFF) {

    inner class ViewHolder(
        private val binding: ItemInstalledAppBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: AppItem) = with(binding) {
            tvAppName.text    = item.label
            tvPackageName.text = item.packageName
            ivAppIcon.setImageDrawable(
                root.context.packageManager.getApplicationIcon(item.appInfo)
            )
            // Clear listener before setting checked state to avoid recursive callbacks
            switchBlock.setOnCheckedChangeListener(null)
            switchBlock.isChecked = item.isBlocked
            switchBlock.setOnCheckedChangeListener { _, checked -> onToggle(item, checked) }
            root.setOnClickListener { switchBlock.toggle() }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        ItemInstalledAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) =
        holder.bind(getItem(position))

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<AppItem>() {
            override fun areItemsTheSame(old: AppItem, new: AppItem) =
                old.packageName == new.packageName
            override fun areContentsTheSame(old: AppItem, new: AppItem) = old == new
        }
    }
}

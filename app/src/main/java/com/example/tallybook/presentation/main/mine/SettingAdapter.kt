package com.example.tallybook.presentation.main.mine

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.R

class SettingAdapter(
    private val onItemClick: (String) -> Unit
) : RecyclerView.Adapter<SettingAdapter.VH>() {

    private var items: List<SettingItem> = emptyList()

    fun submit(newItems: List<SettingItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_setting, parent, false)
        return VH(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    inner class VH(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {
        private val iconView: TextView = itemView.findViewById(R.id.ivIcon)
        private val titleView: TextView = itemView.findViewById(R.id.tvTitle)

        fun bind(item: SettingItem) {
            iconView.text = item.icon
            titleView.text = item.title
            itemView.setOnClickListener { onItemClick(item.title) }
        }
    }
}

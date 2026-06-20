package com.example.tallybook.presentation.feature.category

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.data.local.CategoryVisibility
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.databinding.ItemCategoryManageBinding

class CategoryManageAdapter(
    private var items: List<Category>,
    private val onToggleVisibility: (categoryId: Int, visible: Int) -> Unit
) : RecyclerView.Adapter<CategoryManageAdapter.VH>() {

    fun submitList(newItems: List<Category>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemCategoryManageBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return VH(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    inner class VH(private val binding: ItemCategoryManageBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Category) {
            binding.tvIcon.text = item.icon
            binding.tvName.text = item.name

            // 避免复用导致监听重复触发
            binding.switchVisible.setOnCheckedChangeListener(null)
            binding.switchVisible.isChecked = item.isVisible == CategoryVisibility.VISIBLE
            binding.switchVisible.setOnCheckedChangeListener { _, isChecked ->
                val visible = if (isChecked) CategoryVisibility.VISIBLE else CategoryVisibility.HIDDEN
                onToggleVisibility(item.id, visible)
            }
        }
    }
}


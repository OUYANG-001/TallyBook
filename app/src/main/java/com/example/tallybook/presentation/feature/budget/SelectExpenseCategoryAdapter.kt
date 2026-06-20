package com.example.tallybook.presentation.feature.budget

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.R
import com.example.tallybook.data.local.entity.Category
import com.example.tallybook.databinding.ItemSelectExpenseCategoryBinding

class SelectExpenseCategoryAdapter(
    private val onPick: (Category) -> Unit
) : RecyclerView.Adapter<SelectExpenseCategoryAdapter.VH>() {

    private var items: List<Category> = emptyList()
    private var selectedCategoryId: Int? = null

    fun submitList(list: List<Category>) {
        items = list
        notifyDataSetChanged()
    }

    fun setSelectedCategoryId(categoryId: Int?) {
        selectedCategoryId = categoryId
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemSelectExpenseCategoryBinding.inflate(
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

    inner class VH(private val binding: ItemSelectExpenseCategoryBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(category: Category) {
            binding.tvIcon.text = category.icon
            binding.tvName.text = category.name

            if (selectedCategoryId == category.id) {
                binding.root.setCardBackgroundColor(binding.root.context.getColor(R.color.selected_category_bg))
            } else {
                binding.root.setCardBackgroundColor(binding.root.context.getColor(android.R.color.white))
            }
            
            binding.root.setOnClickListener {
                selectedCategoryId = category.id
                notifyDataSetChanged()
                onPick(category)
            }
        }
    }
}

package com.example.tallybook.presentation.feature.budget

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.databinding.ItemCategoryBudgetRowBinding
import java.util.Locale

class CategoryBudgetAdapter : RecyclerView.Adapter<CategoryBudgetAdapter.VH>() {

    private var items: List<CategoryBudgetRowUi> = emptyList()

    fun submitList(list: List<CategoryBudgetRowUi>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemCategoryBudgetRowBinding.inflate(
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

    class VH(private val binding: ItemCategoryBudgetRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(row: CategoryBudgetRowUi) {
            binding.tvIcon.text = row.icon
            binding.tvName.text = row.name
            binding.tvAvailable.text =
                "可用：${String.format(Locale.CHINA, "%.2f", row.budgetFen / 100.0)}"
            binding.tvUsed.text =
                "已用：${String.format(Locale.CHINA, "%.2f", row.usedFen / 100.0)}"
            binding.progress.progress = row.progress
        }
    }
}

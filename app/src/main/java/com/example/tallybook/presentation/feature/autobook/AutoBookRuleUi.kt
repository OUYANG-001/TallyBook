package com.example.tallybook.presentation.feature.autobook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.tallybook.R

data class AutoBookRuleUi(
    val id: Long,
    val typeText: String,
    val periodText: String,
    val scheduleText: String,
    val amountText: String,
    val categoryText: String,
    val noteText: String
)

class AutoBookRuleAdapter(
    private val onDelete: (AutoBookRuleUi) -> Unit
) : RecyclerView.Adapter<AutoBookRuleAdapter.VH>() {

    private var items: List<AutoBookRuleUi> = emptyList()

    fun submit(newItems: List<AutoBookRuleUi>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_auto_book_rule, parent, false)
        return VH(view, onDelete)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    class VH(itemView: View, private val onDelete: (AutoBookRuleUi) -> Unit) : RecyclerView.ViewHolder(itemView) {
        private val tvRuleType: TextView = itemView.findViewById(R.id.tvRuleType)
        private val tvRulePeriod: TextView = itemView.findViewById(R.id.tvRulePeriod)
        private val tvRuleSchedule: TextView = itemView.findViewById(R.id.tvRuleSchedule)
        private val tvRuleAmount: TextView = itemView.findViewById(R.id.tvRuleAmount)
        private val tvRuleCategory: TextView = itemView.findViewById(R.id.tvRuleCategory)
        private val tvRuleNote: TextView = itemView.findViewById(R.id.tvRuleNote)
        private val tvDeleteRule: TextView = itemView.findViewById(R.id.tvDeleteRule)

        fun bind(item: AutoBookRuleUi) {
            tvRuleType.text = item.typeText
            tvRulePeriod.text = item.periodText
            tvRuleSchedule.text = item.scheduleText
            tvRuleAmount.text = item.amountText
            tvRuleCategory.text = item.categoryText
            tvRuleNote.text = item.noteText
            tvDeleteRule.setOnClickListener { onDelete(item) }
        }
    }
}

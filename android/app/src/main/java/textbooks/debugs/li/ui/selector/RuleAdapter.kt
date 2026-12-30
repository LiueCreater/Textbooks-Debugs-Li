package textbooks.debugs.li.ui.selector

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.databinding.ItemRuleBinding

class RuleAdapter(
    private val onSelect: (SelectorRule) -> Unit,
    private val onDelete: (SelectorRule) -> Unit
) : RecyclerView.Adapter<RuleAdapter.VH>() {

    private val items = mutableListOf<SelectorRule>()

    fun submit(list: List<SelectorRule>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = items.size
            override fun getNewListSize(): Int = list.size
            override fun areItemsTheSame(old: Int, new: Int): Boolean =
                items[old].domain == list[new].domain
            override fun areContentsTheSame(old: Int, new: Int): Boolean =
                items[old] == list[new]
        })
        items.clear()
        items.addAll(list)
        diff.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemRuleBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.binding.domainText.text = item.domain
        holder.binding.builtinBadge.visibility =
            if (item.builtIn) android.view.View.VISIBLE else android.view.View.GONE
        holder.binding.root.setOnClickListener { onSelect(item) }
        holder.binding.deleteButton.setOnClickListener { onDelete(item) }
    }

    override fun getItemCount(): Int = items.size

    class VH(val binding: ItemRuleBinding) : RecyclerView.ViewHolder(binding.root)
}

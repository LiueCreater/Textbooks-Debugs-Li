package textbooks.debugs.li.ui.main

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.databinding.ItemCatalogBinding

class CatalogAdapter(
    private val onClick: (ChapterLink) -> Unit
) : RecyclerView.Adapter<CatalogAdapter.VH>() {

    private val items = mutableListOf<ChapterLink>()

    fun submit(list: List<ChapterLink>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = items.size
            override fun getNewListSize(): Int = list.size
            override fun areItemsTheSame(old: Int, new: Int): Boolean =
                items[old].url == list[new].url
            override fun areContentsTheSame(old: Int, new: Int): Boolean =
                items[old] == list[new]
        })
        items.clear()
        items.addAll(list)
        diff.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemCatalogBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.binding.indexText.text = (position + 1).toString()
        holder.binding.titleText.text = item.title
        holder.binding.root.setOnClickListener { onClick(item) }
    }

    override fun getItemCount(): Int = items.size

    class VH(val binding: ItemCatalogBinding) : RecyclerView.ViewHolder(binding.root)
}

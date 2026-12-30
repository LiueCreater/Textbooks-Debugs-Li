package textbooks.debugs.li.ui.main

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import textbooks.debugs.li.R
import textbooks.debugs.li.core.batch.BatchChapterState
import textbooks.debugs.li.core.batch.ChapterStatus
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.databinding.ItemBatchChapterBinding

/** 批量章节列表：序号/标题/状态/字数，条目支持设为起点、终点、导出本章。 */
class BatchChapterAdapter(
    private val onSetStart: (ChapterLink) -> Unit,
    private val onSetEnd: (ChapterLink) -> Unit,
    private val onExport: (BatchChapterState) -> Unit
) : RecyclerView.Adapter<BatchChapterAdapter.VH>() {

    private val items = mutableListOf<BatchChapterState>()

    fun submit(list: List<BatchChapterState>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    inner class VH(val binding: ItemBatchChapterBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemBatchChapterBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val state = items[position]
        val context = holder.itemView.context
        with(holder.binding) {
            indexText.text = "#${state.index + 1}"
            titleText.text = state.link.title
            statusText.text = statusLabel(context, state.status)
            wordsText.text = context.getString(R.string.batch_item_words, state.wordCount)
            errorText.text = state.error ?: ""
            errorText.isVisible = !state.error.isNullOrBlank()
            startButton.setOnClickListener { onSetStart(state.link) }
            endButton.setOnClickListener { onSetEnd(state.link) }
            exportButton.setOnClickListener { onExport(state) }
        }
    }

    override fun getItemCount(): Int = items.size

    private fun statusLabel(context: android.content.Context, status: ChapterStatus): String =
        when (status) {
            ChapterStatus.PENDING -> context.getString(R.string.batch_status_pending)
            ChapterStatus.RUNNING -> context.getString(R.string.batch_status_running)
            ChapterStatus.SUCCESS -> context.getString(R.string.batch_status_success)
            ChapterStatus.FAILED -> context.getString(R.string.batch_status_failed)
            ChapterStatus.SKIPPED -> context.getString(R.string.batch_status_skipped)
        }
}

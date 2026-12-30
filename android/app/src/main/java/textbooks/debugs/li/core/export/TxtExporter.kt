package textbooks.debugs.li.core.export

import textbooks.debugs.li.core.model.ChapterContent
import textbooks.debugs.li.core.parse.TextCleaner
import java.text.SimpleDateFormat
import java.util.Locale

/** UTF-8 TXT 导出装配：声明头、章节正文、BOM 字节。 */
object TxtExporter {

    const val DECLARATION =
        "说明：本文件仅供个人学习与技术验证使用，禁止商用、禁止二次发布或传播全文；著作权归原作者及平台所有。"

    /** 批量导出中缺失（未成功抓取）章节的占位信息。 */
    data class MissingChapter(val index: Int, val title: String, val url: String)

    /** 多章导出条目：成功章正文或缺失占位。 */
    sealed class MultiExportItem {
        data class Content(val chapter: ChapterContent) : MultiExportItem()
        data class Missing(val index: Int, val title: String, val url: String) : MultiExportItem()
    }

    private const val TIME_PATTERN = "yyyy-MM-dd HH:mm"

    fun formatTime(epochMs: Long): String =
        SimpleDateFormat(TIME_PATTERN, Locale.CHINA).format(epochMs)

    fun buildHeader(bookTitle: String?, sourceUrl: String, exportedAtEpochMs: Long): String {
        val book = bookTitle?.takeIf { it.isNotBlank() } ?: "未命名"
    return buildString {
            append("书名：").append(book).append("\n")
            append("来源：").append(sourceUrl).append("\n")
            append("导出时间：").append(formatTime(exportedAtEpochMs)).append("\n")
            append(DECLARATION)
        }
    }

    fun buildChapterText(chapter: ChapterContent): String = buildString {
        append(chapter.title)
        if (chapter.paragraphs.isNotEmpty()) {
            append("\n\n").append(TextCleaner.joinParagraphs(chapter.paragraphs))
        }
    }

    fun buildSingleTxt(
        bookTitle: String?,
        chapter: ChapterContent,
        sourceUrl: String,
        exportedAtEpochMs: Long
    ): String {
        val effectiveBookTitle = bookTitle?.takeIf { it.isNotBlank() } ?: chapter.title
        return buildHeader(effectiveBookTitle, sourceUrl, exportedAtEpochMs) +
            "\n\n" + buildChapterText(chapter)
    }

    /**
     * 多章合并 TXT：复用 [buildHeader] 头部；按 [items] 给定顺序交错渲染成功章与缺失占位。
     */
    fun buildMultiTxt(
        bookTitle: String?,
        sourceUrl: String,
        exportedAtEpochMs: Long,
        items: List<MultiExportItem>
    ): String {
        val header = buildHeader(bookTitle, sourceUrl, exportedAtEpochMs)
        if (items.isEmpty()) return header
        val body = buildString {
            items.forEach { item ->
                when (item) {
                    is MultiExportItem.Content -> {
                        append("\n\n").append(item.chapter.title)
                        if (item.chapter.paragraphs.isNotEmpty()) {
                            append("\n\n")
                                .append(TextCleaner.joinParagraphs(item.chapter.paragraphs))
                        }
                        append("\n")
                    }
                    is MultiExportItem.Missing -> {
                        append("\n\n").append(item.title)
                        append("\n\n【本章未成功抓取，已跳过】来源：").append(item.url).append("\n")
                    }
                }
            }
        }
        return header + body
    }

    /**
     * 便捷重载：chapters 按其列表顺序作为成功章（index = 列表位置），与 missing 按 index
     * 合并排序后渲染。
     */
    fun buildMultiTxt(
        bookTitle: String?,
        sourceUrl: String,
        exportedAtEpochMs: Long,
        chapters: List<ChapterContent>,
        missing: List<MissingChapter> = emptyList()
    ): String {
        val merged = chapters.mapIndexed { index, chapter -> index to MultiExportItem.Content(chapter) } +
            missing.map { it.index to MultiExportItem.Missing(it.index, it.title, it.url) }
        val items = merged.sortedWith(
            compareBy({ it.first }, { if (it.second is MultiExportItem.Missing) 0 else 1 })
        ).map { it.second }
        return buildMultiTxt(bookTitle, sourceUrl, exportedAtEpochMs, items)
    }

    /** EF BB BF BOM + UTF-8 编码正文。 */
    fun toUtf8BomBytes(text: String): ByteArray {
        val body = text.toByteArray(Charsets.UTF_8)
        return byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body
    }
}

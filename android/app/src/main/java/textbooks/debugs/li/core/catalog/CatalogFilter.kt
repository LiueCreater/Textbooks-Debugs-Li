package textbooks.debugs.li.core.catalog

import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.parse.UrlUtils

/** 目录列表纯内存搜索/序号跳转过滤。 */
object CatalogFilter {

    /** 按查询过滤章节；空查询返回原列表。 */
    fun filter(chapters: List<ChapterLink>, query: String): List<ChapterLink> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return chapters
        val index = parseIndex(trimmed)
        return chapters.mapIndexedNotNull { position, link ->
            when {
                index != null -> if (position + 1 == index) link else null
                matches(link, trimmed) -> link
                else -> null
            }
        }
    }

    /** 单条匹配：标题包含（小写、去空白），URL chapterId 兜底；序号匹配由 [filter] 按位置判定。 */
    fun matches(link: ChapterLink, query: String): Boolean {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.isEmpty()) return true
        if (normalize(link.title).contains(normalizedQuery)) return true
        val chapterId = UrlUtils.extractChapterId(link.url)
        if (chapterId != null && normalizedQuery == chapterId) return true
        return false
    }

    /** 提取查询中的 1-based 序号：`123`、`第123章` → 123；其余 null。 */
    fun parseIndex(query: String?): Int? {
        if (query.isNullOrBlank()) return null
        return Regex("""\d+""").find(query.trim())?.value?.toIntOrNull()
    }

    private fun normalize(text: String): String =
        text.lowercase().replace(Regex("\\s+"), "")
}

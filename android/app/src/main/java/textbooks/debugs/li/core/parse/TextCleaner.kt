package textbooks.debugs.li.core.parse

/** 正文文本清洗：空白归一、零宽字符剔除、导航/广告短句过滤。不做繁简转换与正文改写。 */
object TextCleaner {

    private val zeroWidthRegex = Regex("[\\u200B-\\u200F\\uFEFF]")
    private val whitespaceRunRegex = Regex("\\s+")

    private val navPrefixes = listOf(
        "热门推荐", "加入书签", "TXT下载", "上一页", "下一页", "下一章",
        "书首页", "章节列表", "网站地图"
    )

    /** 清洗单段文本；过滤后无有效内容时返回空串。 */
    fun cleanParagraph(raw: String): String {
        var text = raw.replace('\u00A0', ' ')
        text = zeroWidthRegex.replace(text, "")
        text = whitespaceRunRegex.replace(text, " ").trim()
        if (text.isEmpty()) return ""
        if (text.length < 30 && navPrefixes.any { text.startsWith(it) }) return ""
        return text
    }

    /** 批量清洗并丢弃空段。 */
    fun cleanParagraphs(raws: List<String>): List<String> =
        raws.map { cleanParagraph(it) }.filter { it.isNotEmpty() }

    /** 段落以空行（两个换行）连接。 */
    fun joinParagraphs(paragraphs: List<String>): String =
        paragraphs.joinToString("\n\n")
}

package textbooks.debugs.li.core.parse

import textbooks.debugs.li.core.model.SelectorRule
import org.jsoup.Jsoup

/** 单章页面解析器。 */
class ChapterParser(private val rule: SelectorRule) {

    data class ParsedChapter(
        val title: String,
        val paragraphs: List<String>,
        val nextPageUrl: String?
    )

    private val nextPageScriptRegex = Regex("""nextpage\s*=\s*"([^"]+)"""")
    private val brSplitRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)

    fun parse(html: String, baseUrl: String): ParsedChapter {
        val doc = Jsoup.parse(html, baseUrl)

        val title = doc.selectFirst(rule.titleSelector)?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackTitle(doc.title())

        val container = doc.selectFirst(rule.contentSelector)
        val rawParagraphs = container?.select(rule.paragraphSelector)
            ?.map { it.text() }
            .orEmpty()
        var paragraphs = TextCleaner.cleanParagraphs(rawParagraphs)

        // 选择器未匹配到非空段落时，按 <br> 换行切分正文容器作为回退分段。
        if (paragraphs.isEmpty() && container != null) {
            paragraphs = splitByBr(container.html())
        }

        val nextPageUrl = doc.select(rule.nextPageSelector)
            .firstOrNull()
            ?.attr("abs:href")
            ?.takeIf { it.isNotBlank() }
            ?: nextPageFromScript(html, baseUrl)

        return ParsedChapter(title, paragraphs, nextPageUrl)
    }

    /** 按 `<br>` 切分 HTML 片段，逐段解析取文本并清洗、过滤空段。 */
    private fun splitByBr(html: String): List<String> {
        val chunks = brSplitRegex.split(html)
        val texts = chunks.map { chunk -> Jsoup.parseBodyFragment(chunk).text() }
        return TextCleaner.cleanParagraphs(texts)
    }

    private fun fallbackTitle(rawTitle: String?): String {
        if (rawTitle.isNullOrBlank()) return ""
        return rawTitle.split('_', '-').firstOrNull()?.trim().orEmpty()
    }

    private fun nextPageFromScript(html: String, baseUrl: String): String? {
        val match = nextPageScriptRegex.find(html) ?: return null
        val href = match.groupValues[1]
        if (href.isBlank()) return null
        return UrlUtils.resolve(baseUrl, href)
    }
}

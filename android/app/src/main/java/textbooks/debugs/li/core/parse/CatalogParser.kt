package textbooks.debugs.li.core.parse

import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.model.SelectorRule
import org.jsoup.Jsoup

/** 目录页解析器。 */
class CatalogParser(private val rule: SelectorRule) {

    fun parse(html: String, baseUrl: String): List<ChapterLink> {
        val doc = Jsoup.parse(html, baseUrl)
        val list = doc.selectFirst(rule.catalogListSelector) ?: return emptyList()

        val result = mutableListOf<ChapterLink>()
        val seen = mutableSetOf<String>()
        list.select(rule.catalogItemSelector).forEach { el ->
            val rawHref = el.attr("href").trim()
            if (isSkippableLink(rawHref)) return@forEach
            val href = el.attr("abs:href").takeIf { it.isNotBlank() }
                ?: UrlUtils.resolve(baseUrl, rawHref)
            if (href.isBlank()) return@forEach

            var title = el.text().trim()
            if (title.isEmpty()) {
                title = stripBookPrefix(el.attr("title"))
            }
            if (title.isEmpty()) return@forEach

            if (seen.add(href)) result.add(ChapterLink(title, href))
        }
        return result
    }

    /** 拒绝空 href 与 javascript:/#/mailto: 链接（大小写不敏感）；接受 http/https 与相对路径。 */
    private fun isSkippableLink(href: String): Boolean {
        if (href.isEmpty()) return true
        val lower = href.lowercase()
        return lower.startsWith("javascript:") || lower.startsWith("mailto:") || href.startsWith("#")
    }

    /** title 形如「十日终焉 第1章 空屋」时去掉书名前缀。 */
    private fun stripBookPrefix(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val idx = trimmed.indexOf(' ')
        return if (idx > 0 && idx < trimmed.length - 1) trimmed.substring(idx + 1).trim() else trimmed
    }
}

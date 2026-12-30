package textbooks.debugs.li.core.selector

import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.parse.UrlUtils

/** 内置默认选择器（wodushu 站点），字段值见契约 §4.7。 */
object SelectorDefaults {

    const val DOMAIN_WODUSHU = "www.wodushu.com"

    val WODUSHU_RULE: SelectorRule = SelectorRule(
        domain = DOMAIN_WODUSHU,
        catalogListSelector = "#chapter_list",
        catalogItemSelector = "li a",
        titleSelector = "h1.title",
        contentSelector = "#content",
        paragraphSelector = "p",
        nextPageSelector = ".section-opt a:contains(下一页), .section-opt a:contains(下一章)",
        catalogPagerSelector = "a:contains(下一页)",
        builtIn = true
    )

    fun defaultRule(): SelectorRule = WODUSHU_RULE

    /**
     * 按 URL 或域名匹配规则：host 完全相等，或 host 以 "."+domain 结尾；
     * 匹配不到返回内置默认规则。
     */
    fun findRule(rules: List<SelectorRule>, urlOrDomain: String?): SelectorRule {
        if (urlOrDomain.isNullOrBlank()) return WODUSHU_RULE
        val host = UrlUtils.domainOf(urlOrDomain) ?: urlOrDomain.lowercase().trim()
        for (rule in rules) {
            val candidate = rule.domain.lowercase()
            if (host == candidate || host.endsWith(".$candidate")) return rule
        }
        return WODUSHU_RULE
    }
}

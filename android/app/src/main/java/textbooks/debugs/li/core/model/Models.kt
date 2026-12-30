package textbooks.debugs.li.core.model

/** 目录条目：章节标题与可访问 URL。 */
data class ChapterLink(val title: String, val url: String)

/** 抓取完成的单章内容（含章内分页合并结果）。 */
data class ChapterContent(
    val title: String,
    val paragraphs: List<String>,
    val pageCount: Int,
    val sourceUrl: String,
    val wordCount: Int = paragraphs.joinToString("").count { !it.isWhitespace() }
)

/** 抓取运行参数。所有默认值见契约 §4.1。 */
data class CrawlSettings(
    val intervalMs: Long = 1500L,
    val minIntervalMs: Long = 800L,
    val maxRetries: Int = 3,
    val connectTimeoutSec: Long = 15L,
    val readTimeoutSec: Long = 20L,
    val maxChapterPages: Int = 50,
    val userAgent: String = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
)

/** 单域名选择器规则。 */
data class SelectorRule(
    val domain: String,
    val catalogListSelector: String,
    val catalogItemSelector: String,
    val titleSelector: String,
    val contentSelector: String,
    val paragraphSelector: String,
    val nextPageSelector: String,
    val catalogPagerSelector: String? = null,
    val builtIn: Boolean = false
)

/** 持久化的规则集合：全部规则 + 当前生效域名。 */
data class RuleSet(val rules: List<SelectorRule>, val activeDomain: String)

/** robots.txt 检查结果（仅提示，不阻断）。 */
data class RobotsResult(
    val fetched: Boolean,
    val allowed: Boolean?, // true 允许 / false 禁止 / null 无法获取或无法判定
    val raw: String,
    val message: String
)

/** 一次 HTTP 抓取结果。 */
data class FetchedPage(val url: String, val html: String, val code: Int = 200)

/** 结构化错误。 */
data class CrawlError(
    val kind: Kind,
    val message: String,
    val httpCode: Int? = null,
    val retryAfterSec: Long? = null,
    val cause: Throwable? = null
) {
    enum class Kind { NETWORK, HTTP, SELECTOR_MISS, EMPTY_CONTENT, PAGE_LIMIT, PARSE, CANCELLED, UNKNOWN }
}

/** 抓取结果包装：成功携带值，失败携带结构化错误。 */
sealed class CrawlResult<out T> {
    data class Success<T>(val value: T) : CrawlResult<T>()
    data class Failure(val error: CrawlError) : CrawlResult<Nothing>()
}

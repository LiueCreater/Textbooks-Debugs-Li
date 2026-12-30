package textbooks.debugs.li.core.crawl

import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.model.CrawlError
import textbooks.debugs.li.core.model.CrawlResult
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.net.CrawlException
import textbooks.debugs.li.core.net.PageFetcher
import textbooks.debugs.li.core.parse.CatalogParser
import textbooks.debugs.li.core.parse.UrlUtils
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import org.jsoup.Jsoup

/**
 * 目录辅助入口：从首页起按目录分页选择器翻页解析，最多 [MAX_CATALOG_PAGES] 页；
 * 无下一页、URL 重复即停；页间间隔 [intervalMs]。仅作章节列表辅助回填，不做批量抓取。
 */
class CatalogCrawler(
    private val fetcher: PageFetcher,
    private val settings: CrawlSettings,
    private val parserFactory: (SelectorRule) -> CatalogParser = { CatalogParser(it) },
    private val intervalMs: Long = settings.intervalMs
) {
    companion object {
        private const val MAX_CATALOG_PAGES = 14
    }

    suspend fun crawl(
        firstPageUrl: String,
        rule: SelectorRule,
        onPage: suspend (page: Int, count: Int) -> Unit = { _, _ -> }
    ): CrawlResult<List<ChapterLink>> {
        val parser = parserFactory(rule)
        val merged = linkedMapOf<String, ChapterLink>()
        val visited = mutableSetOf<String>()
        var currentUrl = firstPageUrl
        var page = 1

        while (page <= MAX_CATALOG_PAGES) {
            val fetched = try {
                fetcher.fetch(currentUrl, refererOf(currentUrl))
            } catch (e: CrawlException) {
                return CrawlResult.Failure(e.error)
            } catch (e: CancellationException) {
                return CrawlResult.Failure(CrawlError(CrawlError.Kind.CANCELLED, "已取消", cause = e))
            } catch (e: Throwable) {
                return CrawlResult.Failure(
                    CrawlError(CrawlError.Kind.UNKNOWN, "未知错误：${e.message}", cause = e)
                )
            }

            val links = try {
                parser.parse(fetched.html, currentUrl)
            } catch (e: Throwable) {
                return CrawlResult.Failure(
                    CrawlError(CrawlError.Kind.PARSE, "解析失败：${e.message}", cause = e)
                )
            }

            links.forEach { merged.putIfAbsent(it.url, it) }
            onPage(page, merged.size)

            val nextUrl = nextPagerUrl(fetched.html, currentUrl, rule) ?: break
            if (nextUrl == currentUrl || !visited.add(nextUrl)) break

            try {
                delay(intervalMs)
            } catch (e: CancellationException) {
                return CrawlResult.Failure(CrawlError(CrawlError.Kind.CANCELLED, "已取消", cause = e))
            }

            currentUrl = nextUrl
            page++
        }

        return CrawlResult.Success(merged.values.toList())
    }

    private fun nextPagerUrl(html: String, baseUrl: String, rule: SelectorRule): String? {
        val doc = Jsoup.parse(html, baseUrl)
        val selector = rule.catalogPagerSelector ?: "a:contains(下一页)"
        return doc.select(selector)
            .firstOrNull()
            ?.attr("abs:href")
            ?.takeIf { it.isNotBlank() }
    }

    private fun refererOf(url: String): String? {
        val host = UrlUtils.domainOf(url) ?: return null
        val scheme = Regex("""^([a-zA-Z]+)://""").find(url)?.groupValues?.get(1) ?: "https"
        return "$scheme://$host/"
    }
}

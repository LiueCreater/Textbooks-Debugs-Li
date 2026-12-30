package textbooks.debugs.li.core.crawl

import textbooks.debugs.li.core.model.ChapterContent
import textbooks.debugs.li.core.model.CrawlError
import textbooks.debugs.li.core.model.CrawlResult
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.net.CrawlException
import textbooks.debugs.li.core.net.PageFetcher
import textbooks.debugs.li.core.parse.ChapterParser
import textbooks.debugs.li.core.parse.UrlUtils
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException

/**
 * 单章抓取：串行合并章内分页。
 * 分页继续条件：下一页 URL 的 chapterId 与起始章相同；不同则本章结束；
 * 超过 [CrawlSettings.maxChapterPages] 触发保护上限。
 */
class ChapterCrawler(
    private val fetcher: PageFetcher,
    private val settings: CrawlSettings,
    private val parserFactory: (SelectorRule) -> ChapterParser = { ChapterParser(it) },
    private val intervalMs: Long = settings.intervalMs
) {
    suspend fun crawl(
        startUrl: String,
        rule: SelectorRule,
        onPage: suspend (page: Int, accumulatedParagraphs: Int) -> Unit = { _, _ -> }
    ): CrawlResult<ChapterContent> {
        val parser = parserFactory(rule)
        val merged = mutableListOf<String>()
        var title = ""
        var currentUrl = startUrl
        var page = 1
        val startChapterId = UrlUtils.extractChapterId(startUrl)

        while (page <= settings.maxChapterPages) {
            val fetched = try {
                fetcher.fetch(currentUrl, refererOf(startUrl))
            } catch (e: CrawlException) {
                return CrawlResult.Failure(e.error)
            } catch (e: CancellationException) {
                return CrawlResult.Failure(CrawlError(CrawlError.Kind.CANCELLED, "已取消", cause = e))
            } catch (e: Throwable) {
                return CrawlResult.Failure(
                    CrawlError(CrawlError.Kind.UNKNOWN, "未知错误：${e.message}", cause = e)
                )
            }

            val parsed = try {
                parser.parse(fetched.html, currentUrl)
            } catch (e: Throwable) {
                return CrawlResult.Failure(
                    CrawlError(CrawlError.Kind.PARSE, "解析失败：${e.message}", cause = e)
                )
            }

            if (page == 1 && parsed.paragraphs.isEmpty()) {
                return CrawlResult.Failure(
                    CrawlError(CrawlError.Kind.EMPTY_CONTENT, "正文为空，可能选择器不匹配或章节无内容")
                )
            }

            if (title.isEmpty()) title = parsed.title
            merged.addAll(parsed.paragraphs)
            onPage(page, merged.size)

            val next = parsed.nextPageUrl
            if (next.isNullOrBlank()) break

            val nextId = UrlUtils.extractChapterId(next)
            if (startChapterId == null || nextId == null || nextId != startChapterId) break

            if (page >= settings.maxChapterPages) {
                return CrawlResult.Failure(
                    CrawlError(
                        CrawlError.Kind.PAGE_LIMIT,
                        "章节分页数超过保护上限 ${settings.maxChapterPages}，已停止"
                    )
                )
            }

            try {
                delay(intervalMs)
            } catch (e: CancellationException) {
                return CrawlResult.Failure(CrawlError(CrawlError.Kind.CANCELLED, "已取消", cause = e))
            }

            currentUrl = next
            page++
        }

        if (page > settings.maxChapterPages) {
            return CrawlResult.Failure(
                CrawlError(
                    CrawlError.Kind.PAGE_LIMIT,
                    "章节分页数超过保护上限 ${settings.maxChapterPages}，已停止"
                )
            )
        }

        return CrawlResult.Success(
            ChapterContent(
                title = title,
                paragraphs = merged.toList(),
                pageCount = page,
                sourceUrl = startUrl
            )
        )
    }

    private fun refererOf(url: String): String? {
        val host = UrlUtils.domainOf(url) ?: return null
        val scheme = Regex("""^([a-zA-Z]+)://""").find(url)?.groupValues?.get(1) ?: "https"
        return "$scheme://$host/"
    }
}

package textbooks.debugs.li

import textbooks.debugs.li.core.crawl.ChapterCrawler
import textbooks.debugs.li.core.model.CrawlError
import textbooks.debugs.li.core.model.CrawlResult
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.model.FetchedPage
import textbooks.debugs.li.core.net.PageFetcher
import textbooks.debugs.li.core.selector.SelectorDefaults
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterCrawlerPaginationTest {

    private val rule = SelectorDefaults.defaultRule()
    private val p1Url = "https://www.wodushu.com/read/159403/48009699.html"
    private val p2Url = "https://www.wodushu.com/read/159403/48009699_2.html"

    private fun loadSample(name: String): String =
        javaClass.getResourceAsStream("/samples/$name")!!.bufferedReader().use { it.readText() }

    private class FakePageFetcher(private val handler: (String) -> String) : PageFetcher {
        val requested = mutableListOf<String>()
        override fun fetch(url: String, referer: String?): FetchedPage {
            requested.add(url)
            return FetchedPage(url, handler(url), 200)
        }
    }

    @Test
    fun `merges two sample pages and stops at next chapter`() = runTest {
        val samples = mapOf(
            p1Url to loadSample("chapter_48009699_p1.html"),
            p2Url to loadSample("chapter_48009699_p2.html")
        )
        val fetcher = FakePageFetcher { samples[it] ?: error("unexpected url: $it") }
        val crawler = ChapterCrawler(fetcher, CrawlSettings(intervalMs = 0L), intervalMs = 0L)

        val result = crawler.crawl(p1Url, rule)

        assertTrue(result is CrawlResult.Success)
        val content = (result as CrawlResult.Success).value
        assertEquals("第1章 空屋", content.title)
        assertEquals(2, content.pageCount)
        assertEquals(66, content.paragraphs.size)
        assertEquals(2, fetcher.requested.size)
    }

    @Test
    fun `continues same chapter synthetic pages until no next link`() = runTest {
        val fetcher = FakePageFetcher { url ->
            val pageNo = syntheticPageNo(url)
            val next = if (pageNo < 3) "/read/159403/1001_${pageNo + 1}.html" else null
            syntheticHtml(pageNo, next)
        }
        val crawler = ChapterCrawler(fetcher, CrawlSettings(intervalMs = 0L), intervalMs = 0L)

        val result = crawler.crawl("https://www.wodushu.com/read/159403/1001.html", rule)

        assertTrue(result is CrawlResult.Success)
        val content = (result as CrawlResult.Success).value
        assertEquals(3, content.pageCount)
        assertEquals(3, content.paragraphs.size)
        assertEquals(3, fetcher.requested.size)
    }

    @Test
    fun `hits page limit protection after 50 pages`() = runTest {
        val fetcher = FakePageFetcher { url ->
            val pageNo = syntheticPageNo(url)
            // 持续返回同章下一页，由 crawler 的 50 页保护上限兜底
            val next = "/read/159403/1001_${pageNo + 1}.html"
            syntheticHtml(pageNo, next)
        }
        val settings = CrawlSettings(intervalMs = 0L, maxChapterPages = 50)
        val crawler = ChapterCrawler(fetcher, settings, intervalMs = 0L)

        val result = crawler.crawl("https://www.wodushu.com/read/159403/1001.html", rule)

        assertTrue(result is CrawlResult.Failure)
        val error = (result as CrawlResult.Failure).error
        assertEquals(CrawlError.Kind.PAGE_LIMIT, error.kind)
        assertEquals(50, fetcher.requested.size)
    }

    private fun syntheticPageNo(url: String): Int {
        val match = Regex("""1001(?:_(\d+))?\.html""").find(url) ?: return 1
        return match.groupValues[1].takeIf { it.isNotEmpty() }?.toInt() ?: 1
    }

    private fun syntheticHtml(pageNo: Int, nextHref: String?): String = buildString {
        append("<html><head><title>第1章 测试</title></head><body>")
        append("<h1 class=\"title\">第1章 测试</h1>")
        append("<div id=\"content\"><p>段落 $pageNo</p></div>")
        append("<div class=\"section-opt\">")
        if (nextHref != null) append("<a href=\"$nextHref\">下一页</a>")
        append("</div></body></html>")
    }
}

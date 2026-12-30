package textbooks.debugs.li

import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.parse.ChapterParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** xyyuedu《盛夏的方程式》正文页：正文用 <br> 换行、无 <p>，依赖 v0.3.1 的 <br> 分段回退。 */
class ChapterParserXyyTest {

    private val rule = SelectorRule(
        domain = "www.xyyuedu.com",
        catalogListSelector = "ul.zhangjie2",
        catalogItemSelector = "li a",
        titleSelector = "#arcxs_title h1",
        contentSelector = "#onearcxsbd",
        paragraphSelector = "p",
        nextPageSelector = ".mzpage a:contains(下一页)",
        catalogPagerSelector = ".list-pages a:contains(下一页)"
    )

    private val baseUrl =
        "https://www.xyyuedu.com/wgmz/dongyeguiwu/shengxiadefangchengshi/284376.html"

    private fun loadSample(name: String): String =
        javaClass.getResourceAsStream("/samples/$name")!!.bufferedReader().use { it.readText() }

    @Test
    fun `xyy chapter falls back to br split paragraphs`() {
        val parsed = ChapterParser(rule).parse(loadSample("xyy_chapter_284376.html"), baseUrl)

        assertTrue("paragraphs > 10, actual ${parsed.paragraphs.size}", parsed.paragraphs.size > 10)
        assertTrue(parsed.paragraphs.any { it.contains("柄崎恭平") })
        assertEquals("第1节", parsed.title)
        assertNull(parsed.nextPageUrl)
    }

    @Test
    fun `second xyy chapter also parses title and paragraphs`() {
        val parsed = ChapterParser(rule).parse(loadSample("xyy_chapter_284377.html"), baseUrl)
        assertTrue(parsed.paragraphs.size > 10)
        assertTrue(parsed.title.isNotEmpty())
        assertNull(parsed.nextPageUrl)
    }
}

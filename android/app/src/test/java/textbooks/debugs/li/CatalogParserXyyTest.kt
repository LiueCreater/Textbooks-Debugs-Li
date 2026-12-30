package textbooks.debugs.li

import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.parse.CatalogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** xyyuedu 目录页：根相对链接需正确补全；不再限定 /read/ 路径。 */
class CatalogParserXyyTest {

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
        "https://www.xyyuedu.com/wgmz/dongyeguiwu/shengxiadefangchengshi/"

    private fun loadSample(name: String): String =
        javaClass.getResourceAsStream("/samples/$name")!!.bufferedReader().use { it.readText() }

    @Test
    fun `xyy catalog parses 63 links and resolves relative urls`() {
        val links = CatalogParser(rule).parse(loadSample("xyy_catalog.html"), baseUrl)

        assertEquals(63, links.size)
        assertTrue(links.all { it.url.startsWith("https://www.xyyuedu.com/") })

        val first = links.first()
        assertTrue(first.url.endsWith("284376.html"))
        assertEquals("第1节", first.title)

        val last = links.last()
        assertTrue(last.url.endsWith("284438.html"))
        assertEquals("第64节", last.title)
    }
}

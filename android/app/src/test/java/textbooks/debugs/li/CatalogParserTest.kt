package textbooks.debugs.li

import textbooks.debugs.li.core.parse.CatalogParser
import textbooks.debugs.li.core.selector.SelectorDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogParserTest {

    private val rule = SelectorDefaults.defaultRule()
    private val baseUrl = "https://www.wodushu.com/book/159403/"

    private fun loadSample(name: String): String =
        javaClass.getResourceAsStream("/samples/$name")!!.bufferedReader().use { it.readText() }

    @Test
    fun `catalog page1 parses 100 chapter links`() {
        val links = CatalogParser(rule).parse(loadSample("catalog_page1.html"), baseUrl)
        assertEquals(100, links.size)

        val first = links.first()
        assertTrue(first.url.endsWith("/read/159403/48009699.html"))
        assertEquals("第1章 空屋", first.title)
        assertTrue(first.url.startsWith("https://www.wodushu.com/"))

        val last = links.last()
        assertTrue(last.url.endsWith("/read/159403/48009915.html"))
        assertEquals("第100章 韩一墨的担忧", last.title)
    }

    @Test
    fun `catalog page2 parses 100 chapter links`() {
        val links = CatalogParser(rule).parse(loadSample("catalog_page2.html"), baseUrl)
        assertEquals(100, links.size)

        val first = links.first()
        assertTrue(first.url.endsWith("/read/159403/48009917.html"))
        assertEquals("第101章 破灾", first.title)

        val last = links.last()
        assertTrue(last.url.endsWith("/read/159403/48010139.html"))
        assertEquals("第200章 纯粹的恶", last.title)
    }

    @Test
    fun `relative urls are resolved against host`() {
        val links = CatalogParser(rule).parse(loadSample("catalog_page1.html"), baseUrl)
        assertTrue(links.all { it.url.startsWith("https://www.wodushu.com/read/") })
    }
}

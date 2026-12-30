package textbooks.debugs.li

import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.parse.CatalogParser
import textbooks.debugs.li.core.range.RangeLocator
import textbooks.debugs.li.core.range.RangeResult
import textbooks.debugs.li.core.selector.SelectorDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeLocatorTest {

    private val rule = SelectorDefaults.defaultRule()
    private val baseUrl = "https://www.wodushu.com/book/159403/"

    private val catalog: List<ChapterLink> by lazy {
        val html = javaClass.getResourceAsStream("/samples/catalog_page1.html")!!
            .bufferedReader().use { it.readText() }
        CatalogParser(rule).parse(html, baseUrl)
    }

    private fun url(id: String) = "https://www.wodushu.com/read/159403/$id.html"

    @Test
    fun `byIndex resolves 1-based inclusive range`() {
        val result = RangeLocator.byIndex(catalog, 1, 10)
        assertTrue(result is RangeResult.Ok)
        val selection = (result as RangeResult.Ok).selection
        assertEquals(0, selection.startIndex)
        assertEquals(9, selection.endIndex)
        assertEquals(10, selection.chapters.size)
        assertEquals("第1章 空屋", selection.chapters.first().title)
        assertEquals("第10章 结束了？", selection.chapters.last().title)
    }

    @Test
    fun `byUrls locates start and end chapter by chapterId`() {
        val result = RangeLocator.byUrls(catalog, url("48009699"), url("48009915"))
        assertTrue(result is RangeResult.Ok)
        val selection = (result as RangeResult.Ok).selection
        assertEquals(0, selection.startIndex)
        assertEquals(99, selection.endIndex)
        assertEquals(100, selection.chapters.size)
    }

    @Test
    fun `byUrls reverse order swaps automatically with warning`() {
        val result = RangeLocator.byUrls(catalog, url("48009915"), url("48009699"))
        assertTrue(result is RangeResult.Ok)
        val selection = (result as RangeResult.Ok).selection
        assertEquals(0, selection.startIndex)
        assertEquals(99, selection.endIndex)
        assertEquals(100, selection.chapters.size)
        assertTrue(selection.warnings.isNotEmpty())
    }

    @Test
    fun `byIndex out of bounds returns Invalid`() {
        assertTrue(RangeLocator.byIndex(catalog, 1, 101) is RangeResult.Invalid)
        assertTrue(RangeLocator.byIndex(catalog, 0, 5) is RangeResult.Invalid)
        assertTrue(RangeLocator.byIndex(catalog, -1, 5) is RangeResult.Invalid)
    }

    @Test
    fun `unknown url returns Invalid`() {
        val result = RangeLocator.byUrls(catalog, url("48009699"), url("99999999"))
        assertTrue(result is RangeResult.Invalid)
        assertNotNull((result as RangeResult.Invalid).message)
    }

    @Test
    fun `locate mixes chapter number and url`() {
        val result = RangeLocator.locate(catalog, "第1章", url("48009915"))
        assertTrue(result is RangeResult.Ok)
        val selection = (result as RangeResult.Ok).selection
        assertEquals(0, selection.startIndex)
        assertEquals(99, selection.endIndex)
        assertEquals(100, selection.chapters.size)
        assertTrue(selection.warnings.any { it.contains("混合") })
    }

    @Test
    fun `locate both blank returns Invalid`() {
        assertTrue(RangeLocator.locate(catalog, null, "") is RangeResult.Invalid)
    }

    @Test
    fun `locate unknown number returns Invalid`() {
        assertTrue(RangeLocator.locate(catalog, "第999章", "10") is RangeResult.Invalid)
    }

    @Test
    fun `parseNumber extracts first integer from variants`() {
        assertEquals(1, RangeLocator.parseNumber("第1章"))
        assertEquals(10, RangeLocator.parseNumber("10"))
        assertEquals(100, RangeLocator.parseNumber("第100章 韩一墨的担忧"))
        assertEquals(null, RangeLocator.parseNumber("abc"))
        assertEquals(null, RangeLocator.parseNumber(null))
        assertEquals(null, RangeLocator.parseNumber("   "))
    }
}

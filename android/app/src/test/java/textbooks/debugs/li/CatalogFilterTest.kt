package textbooks.debugs.li

import textbooks.debugs.li.core.catalog.CatalogFilter
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.parse.CatalogParser
import textbooks.debugs.li.core.selector.SelectorDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogFilterTest {

    private val catalog: List<ChapterLink> by lazy {
        val html = javaClass.getResourceAsStream("/samples/catalog_page1.html")!!
            .bufferedReader().use { it.readText() }
        CatalogParser(SelectorDefaults.defaultRule())
            .parse(html, "https://www.wodushu.com/book/159403/")
    }

    @Test
    fun `empty query returns full catalog`() {
        assertEquals(100, CatalogFilter.filter(catalog, "").size)
        assertEquals(100, CatalogFilter.filter(catalog, "   ").size)
    }

    @Test
    fun `filter by 1-based index`() {
        val byNumber = CatalogFilter.filter(catalog, "10")
        assertEquals(1, byNumber.size)
        assertEquals("第10章 结束了？", byNumber.first().title)

        val byChapterWord = CatalogFilter.filter(catalog, "第10章")
        assertEquals(1, byChapterWord.size)
        assertEquals("第10章 结束了？", byChapterWord.first().title)
    }

    @Test
    fun `filter by title keyword ignores case and whitespace`() {
        val byKeyword = CatalogFilter.filter(catalog, "空屋")
        assertEquals(1, byKeyword.size)
        assertEquals("第1章 空屋", byKeyword.first().title)

        val withSpaces = CatalogFilter.filter(catalog, " 空 屋 ")
        assertEquals(1, withSpaces.size)
    }

    @Test
    fun `out of range index returns empty`() {
        assertEquals(0, CatalogFilter.filter(catalog, "123").size)
    }

    @Test
    fun `no match returns empty list`() {
        assertEquals(0, CatalogFilter.filter(catalog, "不存在的奇怪关键词xyz").size)
    }

    @Test
    fun `parseIndex extracts number from variants`() {
        assertEquals(123, CatalogFilter.parseIndex("123"))
        assertEquals(123, CatalogFilter.parseIndex("第123章"))
        assertNull(CatalogFilter.parseIndex("abc"))
        assertNull(CatalogFilter.parseIndex(""))
        assertNull(CatalogFilter.parseIndex(null))
    }
}

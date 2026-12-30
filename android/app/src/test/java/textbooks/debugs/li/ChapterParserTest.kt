package textbooks.debugs.li

import textbooks.debugs.li.core.parse.ChapterParser
import textbooks.debugs.li.core.selector.SelectorDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterParserTest {

    private val rule = SelectorDefaults.defaultRule()
    private val p1Url = "https://www.wodushu.com/read/159403/48009699.html"
    private val p2Url = "https://www.wodushu.com/read/159403/48009699_2.html"

    private fun loadSample(name: String): String =
        javaClass.getResourceAsStream("/samples/$name")!!.bufferedReader().use { it.readText() }

    @Test
    fun `chapter page1 parses title paragraphs and same-chapter next page`() {
        val parsed = ChapterParser(rule).parse(loadSample("chapter_48009699_p1.html"), p1Url)
        assertEquals("第1章 空屋", parsed.title)
        assertEquals(33, parsed.paragraphs.size)
        assertNotNull(parsed.nextPageUrl)
        assertTrue(parsed.nextPageUrl!!.endsWith("/read/159403/48009699_2.html"))
    }

    @Test
    fun `chapter page2 parses paragraphs and next chapter link`() {
        val parsed = ChapterParser(rule).parse(loadSample("chapter_48009699_p2.html"), p2Url)
        assertEquals("第1章 空屋", parsed.title)
        assertEquals(33, parsed.paragraphs.size)
        assertNotNull(parsed.nextPageUrl)
        assertTrue(parsed.nextPageUrl!!.endsWith("/read/159403/48009701.html"))
    }
}

package textbooks.debugs.li

import textbooks.debugs.li.core.parse.TextCleaner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextCleanerTest {

    @Test
    fun `trims whitespace and normalizes nbsp`() {
        val raw = "  你好\u00A0世界   "
        assertEquals("你好 世界", TextCleaner.cleanParagraph(raw))
    }

    @Test
    fun `removes zero width characters`() {
        val raw = "文\u200B字\u200C内\uFEFF容"
        assertEquals("文字内容", TextCleaner.cleanParagraph(raw))
    }

    @Test
    fun `collapses consecutive spaces`() {
        assertEquals("一个 两个 三个", TextCleaner.cleanParagraph("一个   两个\t三个"))
    }

    @Test
    fun `blank paragraph becomes empty`() {
        assertEquals("", TextCleaner.cleanParagraph("   \u00A0 \u200B  "))
    }

    @Test
    fun `filters short navigation and ad sentences`() {
        assertEquals("", TextCleaner.cleanParagraph("下一页"))
        assertEquals("", TextCleaner.cleanParagraph(" 加入书签 "))
        assertEquals("", TextCleaner.cleanParagraph("TXT下载"))
        assertEquals("", TextCleaner.cleanParagraph("下一章"))
        assertEquals("", TextCleaner.cleanParagraph("书首页"))
        assertEquals("", TextCleaner.cleanParagraph("章节列表"))
    }

    @Test
    fun `keeps normal body paragraph`() {
        val body = "  他缓缓抬起头，看向了窗外阴沉的天空。 "
        assertEquals("他缓缓抬起头，看向了窗外阴沉的天空。", TextCleaner.cleanParagraph(body))
    }

    @Test
    fun `cleanParagraphs drops empties and joins with blank line`() {
        val raws = listOf("  第一段 ", "", "  下一页 ", "第二段")
        val cleaned = TextCleaner.cleanParagraphs(raws)
        assertEquals(listOf("第一段", "第二段"), cleaned)
        assertEquals("第一段\n\n第二段", TextCleaner.joinParagraphs(cleaned))
    }
}

package textbooks.debugs.li

import textbooks.debugs.li.core.export.TxtExporter
import textbooks.debugs.li.core.model.ChapterContent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TxtExporterTest {

    private val chapter = ChapterContent(
        title = "第1章 空屋",
        paragraphs = listOf("第一段正文。", "第二段正文。"),
        pageCount = 2,
        sourceUrl = "https://www.wodushu.com/read/159403/48009699.html"
    )

    @Test
    fun `bom bytes are ef bb bf followed by utf8 body`() {
        val bytes = TxtExporter.toUtf8BomBytes("你好")
        assertArrayEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()),
            bytes.copyOfRange(0, 3)
        )
        assertTrue(bytes.size > 3)
    }

    @Test
    fun `single txt carries header fields declaration and blank line separated paragraphs`() {
        val text = TxtExporter.buildSingleTxt(
            bookTitle = "十日终焉",
            chapter = chapter,
            sourceUrl = chapter.sourceUrl,
            exportedAtEpochMs = 1700000000000L
        )

        assertTrue(text.startsWith("书名：十日终焉"))
        assertTrue(text.contains("来源：${chapter.sourceUrl}"))
        assertTrue(text.contains("导出时间："))
        assertTrue(text.contains(TxtExporter.DECLARATION))
        assertTrue(text.contains("第1章 空屋"))
        assertTrue(text.contains("第一段正文。\n\n第二段正文。"))
    }

    @Test
    fun `book title falls back to chapter title when blank`() {
        val text = TxtExporter.buildSingleTxt(
            bookTitle = null,
            chapter = chapter,
            sourceUrl = chapter.sourceUrl,
            exportedAtEpochMs = 1700000000000L
        )
        assertTrue(text.startsWith("书名：第1章 空屋"))
    }

    @Test
    fun `formatTime uses yyyy-MM-dd HH mm`() {
        val formatted = TxtExporter.formatTime(1700000000000L)
        assertTrue(Regex("""^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$""").matches(formatted))
    }
}

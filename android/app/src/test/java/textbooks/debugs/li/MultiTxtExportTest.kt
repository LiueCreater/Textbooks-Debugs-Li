package textbooks.debugs.li

import textbooks.debugs.li.core.export.TxtExporter
import textbooks.debugs.li.core.model.ChapterContent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTxtExportTest {

    private val sourceUrl = "https://www.wodushu.com/book/159403/"
    private val url1 = "https://www.wodushu.com/read/159403/48009699.html"
    private val url2 = "https://www.wodushu.com/read/159403/48009701.html"
    private val url3 = "https://www.wodushu.com/read/159403/48009705.html"

    private fun chapter(title: String, paragraphs: List<String>, sourceUrl: String) =
        ChapterContent(title = title, paragraphs = paragraphs, pageCount = 1, sourceUrl = sourceUrl)

    @Test
    fun `multi txt interleaves content and missing placeholders by index`() {
        val ch1 = chapter("第1章 空屋", listOf("第一段正文。", "第二段正文。"), url1)
        val ch3 = chapter("第3章 有技术的人", listOf("第三段正文。"), url3)
        val items = listOf(
            TxtExporter.MultiExportItem.Content(ch1),
            TxtExporter.MultiExportItem.Missing(1, "第2章 说谎", url2),
            TxtExporter.MultiExportItem.Content(ch3)
        )

        val text = TxtExporter.buildMultiTxt("十日终焉", sourceUrl, 1700000000000L, items)

        assertTrue(text.startsWith("书名：十日终焉"))
        assertTrue(text.contains("来源：$sourceUrl"))
        assertTrue(text.contains("导出时间："))
        assertTrue(text.contains(TxtExporter.DECLARATION))

        val first = text.indexOf("第1章 空屋")
        val missing = text.indexOf("第2章 说谎")
        val third = text.indexOf("第3章 有技术的人")
        assertTrue(first >= 0 && missing > first && third > missing)

        assertTrue(text.contains("【本章未成功抓取，已跳过】来源：$url2"))
        assertTrue(text.contains("第一段正文。\n\n第二段正文。"))
    }

    @Test
    fun `multi txt overload merges chapters and missing sorted by index`() {
        val ch1 = chapter("第1章 空屋", listOf("第一段正文。"), url1)
        val ch3 = chapter("第3章 有技术的人", listOf("第三段正文。"), url3)
        val missing = TxtExporter.MissingChapter(1, "第2章 说谎", url2)

        val text = TxtExporter.buildMultiTxt(
            bookTitle = "十日终焉",
            sourceUrl = sourceUrl,
            exportedAtEpochMs = 1700000000000L,
            chapters = listOf(ch1, ch3),
            missing = listOf(missing)
        )

        val first = text.indexOf("第1章 空屋")
        val missingIdx = text.indexOf("第2章 说谎")
        val third = text.indexOf("第3章 有技术的人")
        assertTrue(first >= 0 && missingIdx > first && third > missingIdx)
        assertTrue(text.contains("【本章未成功抓取，已跳过】"))
    }

    @Test
    fun `empty items still carry header and declaration`() {
        val text = TxtExporter.buildMultiTxt(
            "十日终焉", sourceUrl, 1700000000000L,
            emptyList<TxtExporter.MultiExportItem>()
        )
        assertTrue(text.startsWith("书名：十日终焉"))
        assertTrue(text.contains(TxtExporter.DECLARATION))
        assertTrue(!text.contains("第1章 空屋"))
    }

    @Test
    fun `multi txt bytes carry utf8 bom`() {
        val ch1 = chapter("第1章 空屋", listOf("第一段正文。"), url1)
        val text = TxtExporter.buildMultiTxt(
            "十日终焉", sourceUrl, 1700000000000L,
            listOf(TxtExporter.MultiExportItem.Content(ch1))
        )
        val bytes = TxtExporter.toUtf8BomBytes(text)
        assertArrayEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()),
            bytes.copyOfRange(0, 3)
        )
    }
}

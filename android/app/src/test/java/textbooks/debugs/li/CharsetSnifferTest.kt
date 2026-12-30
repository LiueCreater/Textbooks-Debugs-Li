package textbooks.debugs.li

import textbooks.debugs.li.core.net.CharsetSniffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class CharsetSnifferTest {

    private val gbk: Charset = Charset.forName("GBK")
    private val gb18030: Charset = Charset.forName("GB18030")

    private fun loadSample(name: String): String =
        javaClass.getResourceAsStream("/samples/$name")!!.bufferedReader().use { it.readText() }

    @Test
    fun `meta gb2312 sniffs GB18030 and decodes GBK bytes`() {
        val html = """<meta http-equiv="Content-Type" content="text/html; charset=gb2312" /><div>盛夏的方程式 柄崎恭平</div>"""
        val bytes = html.toByteArray(gbk)

        assertEquals(gb18030, CharsetSniffer.detect(bytes, null))
        assertEquals(html, CharsetSniffer.decode(bytes, null))
    }

    @Test
    fun `content-type header gb2312 wins over meta and decodes GBK bytes`() {
        val html = "<div>盛夏的方程式 柄崎恭平</div>"
        val bytes = html.toByteArray(gbk)

        assertEquals(gb18030, CharsetSniffer.detect(bytes, "text/html; charset=gb2312"))
        assertEquals(html, CharsetSniffer.decode(bytes, "text/html; charset=gb2312"))
    }

    @Test
    fun `utf-8 header decodes utf-8 bytes`() {
        val html = "<div>盛夏的方程式 柄崎恭平</div>"
        val bytes = html.toByteArray(StandardCharsets.UTF_8)

        assertEquals(StandardCharsets.UTF_8, CharsetSniffer.detect(bytes, "text/html; charset=utf-8"))
        assertEquals(html, CharsetSniffer.decode(bytes, "text/html; charset=utf-8"))
    }

    @Test
    fun `gb18030 alias maps to GB18030`() {
        assertEquals(gb18030, CharsetSniffer.detect(ByteArray(0), "charset=gb18030"))
        assertEquals(gb18030, CharsetSniffer.detect(ByteArray(0), "charset=GBK"))
    }

    @Test
    fun `no header and no meta falls back to UTF-8`() {
        val bytes = "plain ascii body without charset".toByteArray(StandardCharsets.UTF_8)
        assertEquals(StandardCharsets.UTF_8, CharsetSniffer.detect(bytes, null))
        assertEquals(StandardCharsets.UTF_8, CharsetSniffer.detect(bytes, ""))
    }

    @Test
    fun `real xyy chapter sample decodes Chinese correctly`() {
        // fixture 已转存为 UTF-8；此处仅验证 sniffer 对 UTF-8 样本解码不丢中文。
        val html = loadSample("xyy_chapter_284376.html")
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val decoded = CharsetSniffer.decode(bytes, "text/html; charset=utf-8")
        assertTrue(decoded.contains("柄崎恭平"))
    }
}

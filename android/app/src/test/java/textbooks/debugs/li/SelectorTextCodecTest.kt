package textbooks.debugs.li

import textbooks.debugs.li.core.selector.SelectorDefaults
import textbooks.debugs.li.core.selector.SelectorTextCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectorTextCodecTest {

    @Test
    fun `normalizeDomain strips protocol path trailing slash and lowercases`() {
        assertEquals(
            "www.wodushu.com",
            SelectorTextCodec.normalizeDomain("https://WWW.WoduShu.com/book/159403/")
        )
        assertEquals("example.com", SelectorTextCodec.normalizeDomain("http://example.com/"))
        assertEquals("example.com", SelectorTextCodec.normalizeDomain(" EXAMPLE.com "))
    }

    @Test
    fun `parses chinese and english key blocks separated by dashes`() {
        val text = """
            # 注释行，应被忽略

            [www.wodushu.com]
            域名=www.wodushu.com
            目录列表容器=#chapter_list
            目录条目=li a
            章节标题=h1.title
            正文容器=#content
            段落=p
            下一页链接=.section-opt a:contains(下一页)
            目录分页=a:contains(下一页)

            ---

            [example.com]
            catalogContainer=#list
            catalogItem=li a
            titleSelector=h1
            contentContainer=#content
            paragraphSelector=p
            nextPageSelector=a.next
        """.trimIndent()

        val result = SelectorTextCodec.parse(text)
        assertEquals(2, result.rules.size)
        assertTrue(result.errors.isEmpty())

        val first = result.rules[0]
        assertEquals("www.wodushu.com", first.domain)
        assertEquals("#chapter_list", first.catalogListSelector)
        assertEquals("h1.title", first.titleSelector)

        val second = result.rules[1]
        assertEquals("example.com", second.domain)
        assertEquals("#list", second.catalogListSelector)
        assertEquals("a.next", second.nextPageSelector)
    }

    @Test
    fun `missing selectors fall back to defaults and are recorded in filledFields`() {
        val text = """
            [filled.com]
            域名=filled.com
            段落=p
        """.trimIndent()

        val result = SelectorTextCodec.parse(text)
        assertEquals(1, result.rules.size)
        val block = result.blocks.first()
        assertEquals(SelectorDefaults.defaultRule().catalogListSelector, block.rule!!.catalogListSelector)
        assertTrue(block.filledFields.contains("目录列表容器"))
        assertTrue(block.filledFields.contains("章节标题"))
        assertTrue(block.filledFields.contains("正文容器"))
        assertTrue(block.filledFields.contains("下一页链接"))
        assertTrue(block.filledFields.contains("目录分页"))
        assertTrue(!block.filledFields.contains("段落"))
    }

    @Test
    fun `bad blocks report errors with line numbers and do not pollute rules`() {
        val text = """
            [good.com]
            域名=good.com
            目录列表容器=#good

            ---

            [bad.com]
            bogusKey=123

            ---

            目录列表容器=#no-domain

            ---

            [empty.com]
            目录条目=
        """.trimIndent()

        val result = SelectorTextCodec.parse(text)
        assertEquals(1, result.rules.size)
        assertEquals("good.com", result.rules.first().domain)
        assertTrue(result.errors.any { it.contains("未知字段 bogusKey") })
        assertTrue(result.errors.any { it.contains("缺少域名") })
        assertTrue(result.errors.any { it.contains("值为空") })
        assertTrue(result.errors.all { Regex("第 \\d+ 行").containsMatchIn(it) })
    }

    @Test
    fun `export then parse round trips domain and selectors`() {
        val rule = SelectorDefaults.WODUSHU_RULE.copy(domain = "roundtrip.test", builtIn = false)
        val exported = SelectorTextCodec.export(rule)
        val result = SelectorTextCodec.parse(exported)

        assertEquals(1, result.rules.size)
        val restored = result.rules.first()
        assertEquals(rule.domain, restored.domain)
        assertEquals(rule.catalogListSelector, restored.catalogListSelector)
        assertEquals(rule.catalogItemSelector, restored.catalogItemSelector)
        assertEquals(rule.titleSelector, restored.titleSelector)
        assertEquals(rule.contentSelector, restored.contentSelector)
        assertEquals(rule.paragraphSelector, restored.paragraphSelector)
        assertEquals(rule.nextPageSelector, restored.nextPageSelector)
        assertEquals(rule.catalogPagerSelector, restored.catalogPagerSelector)
    }

    @Test
    fun `export multiple rules keeps block order and domains`() {
        val rules = listOf(
            SelectorDefaults.WODUSHU_RULE.copy(domain = "a.test", builtIn = false),
            SelectorDefaults.WODUSHU_RULE.copy(domain = "b.test", builtIn = false)
        )
        val restored = SelectorTextCodec.parse(SelectorTextCodec.export(rules)).rules
        assertEquals(2, restored.size)
        assertEquals("a.test", restored[0].domain)
        assertEquals("b.test", restored[1].domain)
    }
}

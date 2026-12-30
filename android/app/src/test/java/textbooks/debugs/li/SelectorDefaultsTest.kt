package textbooks.debugs.li

import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.selector.SelectorDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectorDefaultsTest {

    private val defaultRule = SelectorDefaults.WODUSHU_RULE

    @Test
    fun `default rule has all selectors filled and is built in`() {
        assertEquals(SelectorDefaults.DOMAIN_WODUSHU, defaultRule.domain)
        assertTrue(defaultRule.catalogListSelector.isNotBlank())
        assertTrue(defaultRule.catalogItemSelector.isNotBlank())
        assertTrue(defaultRule.titleSelector.isNotBlank())
        assertTrue(defaultRule.contentSelector.isNotBlank())
        assertTrue(defaultRule.paragraphSelector.isNotBlank())
        assertTrue(defaultRule.nextPageSelector.isNotBlank())
        assertTrue(defaultRule.builtIn)
        assertSame(defaultRule, SelectorDefaults.defaultRule())
    }

    @Test
    fun `findRule matches wodushu host with protocol url`() {
        val rules = listOf(defaultRule)
        assertSame(
            defaultRule,
            SelectorDefaults.findRule(rules, "https://www.wodushu.com/read/159403/48009699.html")
        )
        assertSame(defaultRule, SelectorDefaults.findRule(rules, "www.wodushu.com"))
    }

    @Test
    fun `findRule falls back to default for unknown domain`() {
        val rules = listOf(defaultRule)
        assertSame(defaultRule, SelectorDefaults.findRule(rules, "https://example.com/book/1/"))
        assertSame(defaultRule, SelectorDefaults.findRule(rules, null))
    }

    @Test
    fun `findRule matches custom rule by host`() {
        val custom = SelectorRule(
            domain = "m.example.com",
            catalogListSelector = "#list",
            catalogItemSelector = "li a",
            titleSelector = "h1",
            contentSelector = "#content",
            paragraphSelector = "p",
            nextPageSelector = "a.next"
        )
        val rules = listOf(defaultRule, custom)
        assertSame(custom, SelectorDefaults.findRule(rules, "https://m.example.com/book/1/"))
        assertSame(defaultRule, SelectorDefaults.findRule(rules, "https://example.com/"))
    }
}

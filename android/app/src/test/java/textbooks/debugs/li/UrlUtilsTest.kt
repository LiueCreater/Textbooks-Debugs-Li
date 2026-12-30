package textbooks.debugs.li

import textbooks.debugs.li.core.parse.UrlUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {

    @Test
    fun `chapter id strips page suffix`() {
        assertEquals("48009699", UrlUtils.extractChapterId("/read/159403/48009699.html"))
        assertEquals("48009699", UrlUtils.extractChapterId("/read/159403/48009699_2.html"))
    }

    @Test
    fun `same chapter detection`() {
        assertTrue(
            UrlUtils.isSameChapter(
                "https://www.wodushu.com/read/159403/48009699.html",
                "https://www.wodushu.com/read/159403/48009699_2.html"
            )
        )
        assertFalse(
            UrlUtils.isSameChapter(
                "https://www.wodushu.com/read/159403/48009699.html",
                "https://www.wodushu.com/read/159403/48009701.html"
            )
        )
    }

    @Test
    fun `book id extraction`() {
        assertEquals("159403", UrlUtils.extractBookId("https://www.wodushu.com/book/159403/"))
        assertNull(UrlUtils.extractBookId("https://www.wodushu.com/read/159403/48009699.html"))
    }

    @Test
    fun `domain extraction lowercases host`() {
        assertEquals("www.wodushu.com", UrlUtils.domainOf("https://WWW.Wodushu.com/book/159403/"))
    }

    @Test
    fun `resolve completes relative href`() {
        assertEquals(
            "https://www.wodushu.com/read/159403/48009699_2.html",
            UrlUtils.resolve("https://www.wodushu.com/book/159403/", "/read/159403/48009699_2.html")
        )
    }
}

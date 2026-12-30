package textbooks.debugs.li

import textbooks.debugs.li.core.model.CrawlError
import textbooks.debugs.li.core.net.CrawlException
import textbooks.debugs.li.core.net.NetworkClassifier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class NetworkClassifierTest {

    private fun crawlException(kind: CrawlError.Kind, httpCode: Int? = null) =
        CrawlException(CrawlError(kind, "test", httpCode = httpCode))

    @Test
    fun `typical io subclasses are network errors`() {
        assertTrue(NetworkClassifier.isNetworkError(UnknownHostException("no host")))
        assertTrue(NetworkClassifier.isNetworkError(SocketTimeoutException("timeout")))
        assertTrue(NetworkClassifier.isNetworkError(ConnectException("connect failed")))
        assertTrue(NetworkClassifier.isNetworkError(SSLException("ssl handshake")))
        assertTrue(NetworkClassifier.isNetworkError(IOException("io")))
    }

    @Test
    fun `crawl exception with network kind is network error`() {
        assertTrue(NetworkClassifier.isNetworkError(crawlException(CrawlError.Kind.NETWORK)))
    }

    @Test
    fun `http and business crawl exceptions are not network errors`() {
        assertFalse(NetworkClassifier.isNetworkError(crawlException(CrawlError.Kind.HTTP, 404)))
        assertFalse(NetworkClassifier.isNetworkError(crawlException(CrawlError.Kind.SELECTOR_MISS)))
        assertFalse(NetworkClassifier.isNetworkError(crawlException(CrawlError.Kind.EMPTY_CONTENT)))
        assertFalse(NetworkClassifier.isNetworkError(crawlException(CrawlError.Kind.PAGE_LIMIT)))
        assertFalse(NetworkClassifier.isNetworkError(crawlException(CrawlError.Kind.PARSE)))
    }

    @Test
    fun `non io exception is not network error`() {
        assertFalse(NetworkClassifier.isNetworkError(IllegalStateException("bad state")))
        assertFalse(NetworkClassifier.isNetworkError(null as Throwable?))
    }

    @Test
    fun `message overload classifies network and non network text`() {
        assertTrue(NetworkClassifier.isNetworkError("网络异常：连接失败"))
        assertTrue(NetworkClassifier.isNetworkError("UnknownHostException: unable to resolve host"))
        assertFalse(NetworkClassifier.isNetworkError("HTTP 404：页面不存在"))
        assertFalse(NetworkClassifier.isNetworkError("正文为空"))
        assertFalse(NetworkClassifier.isNetworkError(null as String?))
        assertFalse(NetworkClassifier.isNetworkError(""))
    }
}

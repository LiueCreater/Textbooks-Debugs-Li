package textbooks.debugs.li.core.net

import textbooks.debugs.li.core.model.CrawlError
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.model.FetchedPage
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import kotlin.math.pow

/**
 * 基于 OkHttp 的页面抓取器。
 *
 * - 每次请求带 User-Agent、Accept-Language: zh-CN、Referer（可空）；
 * - IOException 与 429/503 可重试，其余 4xx/5xx 不重试；
 * - 重试指数退避 1s/2s/4s 封顶；429/503 优先读取 Retry-After（秒，数字；HTTP-date 按退避）；
 * - 最终失败抛 [CrawlException]，携带结构化 [CrawlError]。
 */
class HttpPageFetcher(
    private val client: OkHttpClient,
    private val settings: CrawlSettings
) : PageFetcher {

    override fun fetch(url: String, referer: String?): FetchedPage {
        var lastError: CrawlError? = null
        for (attempt in 0..settings.maxRetries) {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", settings.userAgent)
                .header("Accept-Language", "zh-CN")
                .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
                .get()
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val code = response.code
                    if (code in 200..299) {
                        val bytes = response.body?.bytes() ?: ByteArray(0)
                        val html = CharsetSniffer.decode(bytes, response.header("Content-Type"))
                        return FetchedPage(url, html, code)
                    }
                    val retryAfter = parseRetryAfter(response.header("Retry-After"))
                    val retryable = code == 429 || code == 503
                    val error = CrawlError(
                        kind = CrawlError.Kind.HTTP,
                        message = "HTTP $code",
                        httpCode = code,
                        retryAfterSec = retryAfter
                    )
                    if (!retryable || attempt == settings.maxRetries) {
                        throw CrawlException(error)
                    }
                    lastError = error
                    sleepBeforeRetry(attempt, retryAfter)
                }
            } catch (e: CrawlException) {
                throw e
            } catch (e: IOException) {
                if (attempt == settings.maxRetries) {
                    throw CrawlException(
                        CrawlError(CrawlError.Kind.NETWORK, "网络异常：${e.message}", cause = e)
                    )
                }
                lastError = CrawlError(CrawlError.Kind.NETWORK, "网络异常：${e.message}", cause = e)
                sleepBeforeRetry(attempt, null)
            }
        }
        throw CrawlException(lastError ?: CrawlError(CrawlError.Kind.UNKNOWN, "未知错误"))
    }

    /** 退避等待：Retry-After 优先；否则 1s/2s/4s 指数退避封顶。 */
    private fun sleepBeforeRetry(attempt: Int, retryAfterSec: Long?) {
        val seconds = retryAfterSec ?: (2.0.pow(attempt).toLong().coerceAtMost(4L))
        try {
            Thread.sleep(seconds.coerceAtLeast(1L) * 1000L)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CrawlException(CrawlError(CrawlError.Kind.CANCELLED, "已取消", cause = e))
        }
    }

    private fun parseRetryAfter(header: String?): Long? {
        if (header.isNullOrBlank()) return null
    val trimmed = header.trim()
        return trimmed.toLongOrNull()?.takeIf { it >= 0L }
    }
}

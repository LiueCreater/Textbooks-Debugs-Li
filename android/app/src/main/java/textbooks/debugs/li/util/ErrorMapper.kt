package textbooks.debugs.li.util

import android.content.res.Resources
import textbooks.debugs.li.R
import textbooks.debugs.li.core.model.CrawlError

/** 契约 §5.2 错误可读映射，供 ViewModel 与选择器测试共用。 */
object ErrorMapper {

    fun map(res: Resources, error: CrawlError, maxRetries: Int): String = when (error.kind) {
        CrawlError.Kind.NETWORK ->
            res.getString(R.string.err_network, maxRetries)

        CrawlError.Kind.HTTP -> {
            val code = error.httpCode ?: 0
            var msg = res.getString(R.string.err_http, code, error.message)
            if (error.retryAfterSec != null) {
                msg += res.getString(R.string.err_http_retry_after, error.retryAfterSec)
            }
            msg
        }

        CrawlError.Kind.SELECTOR_MISS -> res.getString(R.string.err_selector_miss)
        CrawlError.Kind.EMPTY_CONTENT -> res.getString(R.string.err_empty_content)
        CrawlError.Kind.PAGE_LIMIT -> res.getString(R.string.err_page_limit)
        CrawlError.Kind.CANCELLED -> res.getString(R.string.err_cancelled)
        CrawlError.Kind.PARSE -> res.getString(R.string.err_parse, error.message)
        CrawlError.Kind.UNKNOWN -> res.getString(R.string.err_unknown, error.message)
    }
}

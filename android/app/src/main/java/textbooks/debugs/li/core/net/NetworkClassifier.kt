package textbooks.debugs.li.core.net

import textbooks.debugs.li.core.model.CrawlError
import java.io.IOException

/**
 * 网络类错误分类：用于区分「断网/连接失败」（触发自动暂停、回退待抓）与
 * 「业务/解析类失败」（走既有 markFailed 路径）。纯 JVM 判定，不做实际网络探测。
 */
object NetworkClassifier {

    /** 沿 cause 链判定是否为网络类错误。 */
    fun isNetworkError(t: Throwable?): Boolean {
        var current: Throwable? = t
        while (current != null) {
            when (current) {
                // CrawlException 以结构化 kind 为准；HTTP/选择器/正文/分页/解析类均不算网络错误。
                is CrawlException -> return current.error.kind == CrawlError.Kind.NETWORK
                is IOException -> return true
            }
            current = current.cause
        }
        return false
    }

    /**
     * 按错误文案兜底判定。结构化异常优先走 [isNetworkError(Throwable)]；
     * 此重载用于只有 message 的场景（如仓储层持久化的错误文案）。
     */
    fun isNetworkError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val text = message.trim()
        if (text.startsWith("网络异常")) return true
        val lower = text.lowercase()
        return listOf(
            "unknownhost", "unknown host", "sockettimeout", "timeout", "connectexception",
            "failed to connect", "connect timed out", "sslexception", "socketexception",
            "unable to resolve", "no route to host", "network is unreachable"
        ).any { lower.contains(it) }
    }
}

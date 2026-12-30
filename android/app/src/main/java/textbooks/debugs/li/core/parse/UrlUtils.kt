package textbooks.debugs.li.core.parse

/** URL 解析与归一化工具，纯 JVM 实现。 */
object UrlUtils {

    private val chapterIdRegex = Regex("/read/\\d+/(\\d+?)(?:_\\d+)?\\.html")
    private val bookIdRegex = Regex("/book/(\\d+)")
    private val schemeRegex = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*)://""")
    private val hostRegex = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://([^/?#]+)""")

    /**
     * 从章节 URL 提取章节 ID。
     * 例：/read/159403/48009699_2.html -> 48009699；/read/159403/48009699.html -> 48009699。
     */
    fun extractChapterId(url: String): String? {
        chapterIdRegex.find(url)?.let { return it.groupValues[1] }
        // 兜底：文件名去掉 _页码 与 .html 后取末尾数字段
        val lastSegment = url.trimEnd('/').substringAfterLast('/')
        val withoutExt = lastSegment.substringBeforeLast('.', lastSegment)
        val digits = Regex("""(\d+?)(?:_\d+)?$""").find(withoutExt)?.groupValues?.get(1)
        return digits
    }

    /** 从目录/书籍 URL 提取书籍 ID。例：/book/159403/ -> 159403。 */
    fun extractBookId(url: String): String? =
        bookIdRegex.find(url)?.groupValues?.get(1)

    /** 两个 URL 是否属于同一章（chapterId 相同且均可解析）。 */
    fun isSameChapter(urlA: String, urlB: String): Boolean {
        val a = extractChapterId(urlA) ?: return false
        val b = extractChapterId(urlB) ?: return false
        return a == b
    }

    /** 返回 host 原文小写；无法解析返回 null。 */
    fun domainOf(url: String): String? =
        hostRegex.find(url)?.groupValues?.get(1)?.lowercase()

    /** 相对路径补全为绝对 URL（RFC 3986 相对引用合并）；补全失败时原样返回 href。 */
    fun resolve(baseUrl: String, href: String): String {
        if (href.isBlank()) return href
        if (href.startsWith("http://") || href.startsWith("https://")) return href
        if (href.startsWith("//")) {
            val scheme = schemeRegex.find(baseUrl)?.groupValues?.get(1) ?: "https"
            return "$scheme:$href"
        }
        val scheme = schemeRegex.find(baseUrl)?.groupValues?.get(1) ?: return href
        val host = hostRegex.find(baseUrl)?.groupValues?.get(1) ?: return href
        if (href.startsWith("/")) return "$scheme://$host$href"

        val basePath = baseUrl.substringAfter(host).substringBeforeLast('/')
        return "$scheme://$host" + mergePath(basePath, href)
    }

    private fun mergePath(basePath: String, rel: String): String {
        val baseSegments = basePath.split("/").filter { it.isNotEmpty() }
        val stack = ArrayDeque(baseSegments)
        rel.substringBefore('?').substringBefore('#').split("/").forEach { seg ->
            when (seg) {
                "", "." -> Unit
                ".." -> stack.removeLastOrNull()
                else -> stack.addLast(seg)
            }
        }
    return "/" + stack.joinToString("/")
    }
}

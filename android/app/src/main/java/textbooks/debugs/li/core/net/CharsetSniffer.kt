package textbooks.debugs.li.core.net

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * 页面编码探测：Content-Type charset 参数优先，缺失时在前 4096 字节内嗅探
 * `<meta charset>`，仍无法判定回退 UTF-8。
 *
 * gb2312/gbk/gb18030 等中文编码统一映射到 GB18030（GBK/GB2312 超集）。
 */
object CharsetSniffer {

    private const val SAMPLE_LIMIT = 4096

    private val headerCharsetRegex =
        Regex("""charset\s*=\s*["']?([A-Za-z0-9\-_]+)""", RegexOption.IGNORE_CASE)
    private val metaCharsetRegex =
        Regex("""<meta[^>]+charset\s*=\s*["']?([A-Za-z0-9\-_]+)""", RegexOption.IGNORE_CASE)

    /** 优先 Content-Type charset 参数；缺失时嗅探前 4096 字节 meta；仍无法判定回退 UTF-8。 */
    fun detect(bytes: ByteArray, contentTypeHeader: String?): Charset {
        headerCharsetRegex.find(contentTypeHeader ?: "")?.groupValues?.getOrNull(1)
            ?.let { mapped(it)?.let { return it } }

        val sample = bytes.copyOfRange(0, minOf(SAMPLE_LIMIT, bytes.size))
        if (sample.isNotEmpty()) {
            // Latin-1 逐字节无损映射，ASCII 标签与 charset 名不会失真
            val head = String(sample, StandardCharsets.ISO_8859_1)
            metaCharsetRegex.find(head)?.groupValues?.getOrNull(1)
                ?.let { mapped(it)?.let { return it } }
        }
        return StandardCharsets.UTF_8
    }

    /** 便捷解码：detect 后按字符集解码；解码异常回退 UTF-8。 */
    fun decode(bytes: ByteArray, contentTypeHeader: String?): String {
        return try {
            String(bytes, detect(bytes, contentTypeHeader))
        } catch (e: Throwable) {
            String(bytes, StandardCharsets.UTF_8)
        }
    }

    private fun mapped(raw: String): Charset? {
        val name = raw.trim().lowercase()
        return when (name) {
            "utf-8", "utf8" -> StandardCharsets.UTF_8
            "gb2312", "gbk", "gb18030", "gb-k", "gb_2312-80" ->
                runCatching { Charset.forName("GB18030") }.getOrNull()
            else -> runCatching { Charset.forName(name) }.getOrNull()
        }
    }
}

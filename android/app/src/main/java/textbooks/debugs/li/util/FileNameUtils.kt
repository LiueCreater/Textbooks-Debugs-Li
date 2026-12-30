package textbooks.debugs.li.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 文件名清洗与时间戳工具。 */
object FileNameUtils {

    private val unsafeChars = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")

    /** 去掉文件系统非法字符并截断长度。 */
    fun sanitize(raw: String): String {
        val cleaned = raw.replace(unsafeChars, "_").trim()
        return if (cleaned.length > 60) {
            cleaned.substring(0, 60).trimEnd()
        } else {
            cleaned
        }
    }

    /** 文件名时间戳：yyyyMMdd_HHmm。 */
    fun timestamp(epochMs: Long): String =
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date(epochMs))

    /** 建议导出文件名：章节标题_yyyyMMdd_HHmm.txt。 */
    fun suggestedChapterFileName(title: String, epochMs: Long): String {
        val safe = sanitize(title).ifBlank { "章节" }
        return "${safe}_${timestamp(epochMs)}.txt"
    }
}

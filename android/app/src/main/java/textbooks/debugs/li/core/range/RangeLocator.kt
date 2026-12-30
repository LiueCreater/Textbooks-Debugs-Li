package textbooks.debugs.li.core.range

import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.parse.UrlUtils

/**
 * 一次区间定位结果。[startIndex]/[endIndex] 为 0-based 含端点；
 * [chapters] 为目录对应切片；[warnings] 记录自动交换、混合输入等提示。
 */
data class RangeSelection(
    val startIndex: Int,
    val endIndex: Int,
    val chapters: List<ChapterLink>,
    val startInput: String,
    val endInput: String,
    val warnings: List<String>
)

sealed class RangeResult {
    data class Ok(val selection: RangeSelection) : RangeResult()
    data class Invalid(val message: String) : RangeResult()
}

/** 章节区间定位：支持 1-based 序号、章节 URL（chapterId 匹配）与混合输入。 */
object RangeLocator {

    private const val KIND_NUMBER = "序号"
    private const val KIND_URL = "章节链接"

    private data class Resolved(val index: Int, val kind: String)

    /** 1-based 目录序号定位；越界返回 Invalid；start>end 自动交换并加 warning。 */
    fun byIndex(all: List<ChapterLink>, startNumber: Int, endNumber: Int): RangeResult {
        if (all.isEmpty()) return RangeResult.Invalid("目录为空，无法定位区间")
        val start0 = startNumber - 1
        val end0 = endNumber - 1
        if (start0 < 0 || start0 >= all.size) {
            return RangeResult.Invalid("起始序号超出范围（1-${all.size}）")
        }
        if (end0 < 0 || end0 >= all.size) {
            return RangeResult.Invalid("结束序号超出范围（1-${all.size}）")
        }
        val warnings = mutableListOf<String>()
        var (s, e) = start0 to end0
        if (s > e) {
            val tmp = s; s = e; e = tmp
            warnings.add("起止序号已自动交换")
        }
        return RangeResult.Ok(
            RangeSelection(
                startIndex = s,
                endIndex = e,
                chapters = all.subList(s, e + 1).toList(),
                startInput = startNumber.toString(),
                endInput = endNumber.toString(),
                warnings = warnings
            )
        )
    }

    /** URL 按 chapterId 定位；任一找不到返回 Invalid（说明是起点还是终点）；反序自动交换。 */
    fun byUrls(all: List<ChapterLink>, startUrl: String, endUrl: String): RangeResult {
        if (all.isEmpty()) return RangeResult.Invalid("目录为空，无法定位区间")
        val startIdx = indexByUrl(all, startUrl)
            ?: return RangeResult.Invalid("起点章节链接未在目录中找到")
        val endIdx = indexByUrl(all, endUrl)
            ?: return RangeResult.Invalid("终点章节链接未在目录中找到")

        val warnings = mutableListOf<String>()
        var (s, e) = startIdx to endIdx
        if (s > e) {
            val tmp = s; s = e; e = tmp
            warnings.add("起止章节已自动交换")
        }
        return RangeResult.Ok(
            RangeSelection(
                startIndex = s,
                endIndex = e,
                chapters = all.subList(s, e + 1).toList(),
                startInput = startUrl,
                endInput = endUrl,
                warnings = warnings
            )
        )
    }

    /**
     * 统一入口：每个输入独立解析（含 http 或 /read/ 视为 URL，否则提取首个整数，
     * 支持「第1章」/「1」/「10」）；两个输入都为空 Invalid；任一无法定位 Invalid；
     * 解析后按 index 排序交换，warnings 记录交换/混合方式。
     */
    fun locate(all: List<ChapterLink>, startInput: String?, endInput: String?): RangeResult {
        val startBlank = startInput.isNullOrBlank()
        val endBlank = endInput.isNullOrBlank()
        if (startBlank && endBlank) return RangeResult.Invalid("起止输入均为空")

        val start = resolve(all, startInput)
            ?: return RangeResult.Invalid(startErrorLabel(startInput))
        val end = resolve(all, endInput)
            ?: return RangeResult.Invalid(endErrorLabel(endInput))

        val warnings = mutableListOf<String>()
        if (start.kind != end.kind) warnings.add("起止输入混合了序号与章节链接，已分别定位")

        var (s, e) = start.index to end.index
        if (s > e) {
            val tmp = s; s = e; e = tmp
            warnings.add("起止顺序已自动交换")
        }
        return RangeResult.Ok(
            RangeSelection(
                startIndex = s,
                endIndex = e,
                chapters = all.subList(s, e + 1).toList(),
                startInput = startInput?.trim().orEmpty(),
                endInput = endInput?.trim().orEmpty(),
                warnings = warnings
            )
        )
    }

    /** 从文本中提取首个整数；无法提取返回 null。 */
    fun parseNumber(input: String?): Int? {
        if (input.isNullOrBlank()) return null
        return Regex("""\d+""").find(input.trim())?.value?.toIntOrNull()
    }

    private fun resolve(all: List<ChapterLink>, input: String?): Resolved? {
        if (input.isNullOrBlank()) return null
        val trimmed = input.trim()
        if (looksLikeUrl(trimmed)) {
            val idx = indexByUrl(all, trimmed) ?: return null
            return Resolved(idx, KIND_URL)
        }
        val number = parseNumber(trimmed) ?: return null
        val idx = number - 1
        if (idx < 0 || idx >= all.size) return null
        return Resolved(idx, KIND_NUMBER)
    }

    private fun looksLikeUrl(input: String): Boolean =
        input.startsWith("http://", ignoreCase = true) ||
            input.startsWith("https://", ignoreCase = true) ||
            input.contains("/read/")

    private fun indexByUrl(all: List<ChapterLink>, url: String): Int? {
        val chapterId = UrlUtils.extractChapterId(url) ?: return null
        return all.indexOfFirst { UrlUtils.extractChapterId(it.url) == chapterId }
            .takeIf { it >= 0 }
    }

    private fun startErrorLabel(input: String?): String =
        if (looksLikeUrl(input.orEmpty())) "起点章节链接未在目录中找到" else "起点序号无效或超出范围"

    private fun endErrorLabel(input: String?): String =
        if (looksLikeUrl(input.orEmpty())) "终点章节链接未在目录中找到" else "终点序号无效或超出范围"
}

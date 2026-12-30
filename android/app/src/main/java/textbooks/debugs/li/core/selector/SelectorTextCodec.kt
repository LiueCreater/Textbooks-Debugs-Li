package textbooks.debugs.li.core.selector

import textbooks.debugs.li.core.model.SelectorRule

/** 解析后的单个规则块；成功块 [rule] 非空，失败块 [errors] 非空。 */
data class ParsedRuleBlock(
    val lineRange: IntRange,
    val rawDomain: String?,
    val rule: SelectorRule?,
    val errors: List<String>,
    val filledFields: List<String>
)

/** 文本导入结果：成功规则列表 + 全局/逐块错误明细（含行号/字段）。 */
data class ImportResult(
    val blocks: List<ParsedRuleBlock>,
    val rules: List<SelectorRule>,
    val errors: List<String>
)

/**
 * 选择器规则文本批量导入/导出编解码。纯文本解析，无网络、无持久化。
 *
 * 文本格式：`---`（≥3 连字符）或 `[域名]` 分块；`键=值` / `键: 值`（兼容全角 `：`）；
 * `#` 注释与空行忽略；缺字段用默认规则补齐并记入 [ParsedRuleBlock.filledFields]。
 */
object SelectorTextCodec {

    private data class Entry(val line: Int, val key: String, val value: String, val hasSeparator: Boolean)

    private data class RawBlock(
        val headerLine: Int?,
        val headerDomain: String?,
        val entries: MutableList<Entry>
    )

    /** 接受的键 → SelectorRule 规范字段名。 */
    private val KEY_TO_CANONICAL: Map<String, String> = mapOf(
        "domain" to "domain",
        "域名" to "domain",
        "catalogContainer" to "catalogListSelector",
        "目录列表容器选择器" to "catalogListSelector",
        "目录列表容器" to "catalogListSelector",
        "catalogItem" to "catalogItemSelector",
        "目录条目选择器" to "catalogItemSelector",
        "目录条目" to "catalogItemSelector",
        "titleSelector" to "titleSelector",
        "章节标题选择器" to "titleSelector",
        "章节标题" to "titleSelector",
        "contentContainer" to "contentSelector",
        "正文容器选择器" to "contentSelector",
        "正文容器" to "contentSelector",
        "paragraphSelector" to "paragraphSelector",
        "段落选择器" to "paragraphSelector",
        "段落" to "paragraphSelector",
        "nextPageSelector" to "nextPageSelector",
        "下一页链接选择器" to "nextPageSelector",
        "下一页链接" to "nextPageSelector",
        "catalogPager" to "catalogPagerSelector",
        "目录分页选择器" to "catalogPagerSelector",
        "目录分页" to "catalogPagerSelector"
    )

    /** 规范字段名 → 中文展示名（filledFields 与导出文案使用）。 */
    private val CANONICAL_LABEL: Map<String, String> = mapOf(
        "domain" to "域名",
        "catalogListSelector" to "目录列表容器",
        "catalogItemSelector" to "目录条目",
        "titleSelector" to "章节标题",
        "contentSelector" to "正文容器",
        "paragraphSelector" to "段落",
        "nextPageSelector" to "下一页链接",
        "catalogPagerSelector" to "目录分页"
    )

    private val HEADER_REGEX = Regex("""^\[(.+)]$""")
    private val SEPARATOR_REGEX = Regex("""^-{3,}$""")

    /** 解析文本为规则集合；坏块不影响其他块。 */
    fun parse(text: String, defaultRule: SelectorRule = SelectorDefaults.WODUSHU_RULE): ImportResult {
        val rawBlocks = splitBlocks(text)
        val blocks = rawBlocks.map { parseBlock(it, defaultRule) }
        return ImportResult(
            blocks = blocks,
            rules = blocks.mapNotNull { it.rule },
            errors = blocks.flatMap { it.errors }
        )
    }

    /** 导出单条规则为可往返解析的文本。 */
    fun export(rule: SelectorRule): String = buildString {
        append("# 选择器规则导出，可重新导入；字段格式：键=值，# 开头为注释\n")
        append("[${rule.domain}]\n")
        appendLine("域名=${rule.domain}")
        appendLine("目录列表容器=${rule.catalogListSelector}")
        appendLine("目录条目=${rule.catalogItemSelector}")
        appendLine("章节标题=${rule.titleSelector}")
        appendLine("正文容器=${rule.contentSelector}")
        appendLine("段落=${rule.paragraphSelector}")
        appendLine("下一页链接=${rule.nextPageSelector}")
        appendLine("目录分页=${rule.catalogPagerSelector ?: ""}")
    }

    /** 导出多条规则，块间以 `---` 分隔。 */
    fun export(rules: List<SelectorRule>): String =
        rules.joinToString("\n---\n\n") { export(it).trimEnd() }

    /** 域名规范化：trim、去协议/路径/尾斜杠、小写，保留 `www.`。 */
    fun normalizeDomain(input: String): String {
        var d = input.trim().lowercase()
        d = d.removePrefix("http://").removePrefix("https://")
        d = d.substringBefore('/')
        d = d.trimEnd('/')
        return d
    }

    private fun splitBlocks(text: String): List<RawBlock> {
        val blocks = mutableListOf<RawBlock>()
        var current = RawBlock(null, null, mutableListOf())
        text.split("\r?\n".toRegex()).forEachIndexed { index, rawLine ->
            val lineNo = index + 1
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachIndexed

            val header = HEADER_REGEX.matchEntire(trimmed)
            if (header != null) {
                blocks.add(current)
                current = RawBlock(lineNo, header.groupValues[1].trim(), mutableListOf())
                return@forEachIndexed
            }
            if (SEPARATOR_REGEX.matches(trimmed)) {
                blocks.add(current)
                current = RawBlock(null, null, mutableListOf())
                return@forEachIndexed
            }
            val entry = parseEntry(lineNo, trimmed)
            current.entries.add(entry)
        }
        blocks.add(current)
        return blocks.filter { it.headerLine != null || it.entries.isNotEmpty() }
    }

    private fun parseEntry(line: Int, lineText: String): Entry {
        val sepIndex = listOf('=', ':', '：')
            .map { lineText.indexOf(it) }
            .filter { it >= 0 }
            .minOrNull()
        if (sepIndex == null) return Entry(line, lineText.trim(), "", false)
        val key = lineText.substring(0, sepIndex).trim()
        val value = lineText.substring(sepIndex + 1).trim()
        return Entry(line, key, value, true)
    }

    private fun parseBlock(block: RawBlock, defaultRule: SelectorRule): ParsedRuleBlock {
        val errors = mutableListOf<String>()
        val filledFields = mutableListOf<String>()
        val values = mutableMapOf<String, String>()
        var domain = block.headerDomain

        for (entry in block.entries) {
            if (!entry.hasSeparator) {
                errors.add("第 ${entry.line} 行：字段格式应为 键=值")
                continue
            }
            val canonical = KEY_TO_CANONICAL[entry.key.lowercase()]
                ?: KEY_TO_CANONICAL[entry.key]
            if (canonical == null) {
                errors.add("第 ${entry.line} 行：未知字段 ${entry.key}")
                continue
            }
            if (canonical == "domain") {
                domain = entry.value
            } else {
                if (entry.value.isEmpty()) {
                    errors.add("第 ${entry.line} 行：${CANONICAL_LABEL[canonical]} 值为空")
                } else {
                    values[canonical] = entry.value
                }
            }
        }

        val normalizedDomain = normalizeDomain(domain ?: "")
        if (normalizedDomain.isEmpty()) {
            val lineNo = block.headerLine ?: block.entries.firstOrNull()?.line ?: 1
            errors.add("第 $lineNo 行：缺少域名")
        }

        val selectors = linkedMapOf(
            "catalogListSelector" to defaultRule.catalogListSelector,
            "catalogItemSelector" to defaultRule.catalogItemSelector,
            "titleSelector" to defaultRule.titleSelector,
            "contentSelector" to defaultRule.contentSelector,
            "paragraphSelector" to defaultRule.paragraphSelector,
            "nextPageSelector" to defaultRule.nextPageSelector,
            "catalogPagerSelector" to defaultRule.catalogPagerSelector
        )
        for ((canonical, _) in selectors) {
            val supplied = values[canonical]
            if (supplied == null) {
                filledFields.add(CANONICAL_LABEL[canonical] ?: canonical)
            } else {
                selectors[canonical] = supplied
            }
        }

        val lineRange = (block.headerLine ?: block.entries.firstOrNull()?.line ?: 1)..
            (block.entries.lastOrNull()?.line ?: block.headerLine ?: 1)

        if (errors.isNotEmpty()) {
            return ParsedRuleBlock(lineRange, domain, null, errors, filledFields)
        }

        val rule = SelectorRule(
            domain = normalizedDomain,
            catalogListSelector = selectors["catalogListSelector"]!!,
            catalogItemSelector = selectors["catalogItemSelector"]!!,
            titleSelector = selectors["titleSelector"]!!,
            contentSelector = selectors["contentSelector"]!!,
            paragraphSelector = selectors["paragraphSelector"]!!,
            nextPageSelector = selectors["nextPageSelector"]!!,
            catalogPagerSelector = selectors["catalogPagerSelector"],
            builtIn = false
        )
        return ParsedRuleBlock(lineRange, domain, rule, emptyList(), filledFields)
    }
}

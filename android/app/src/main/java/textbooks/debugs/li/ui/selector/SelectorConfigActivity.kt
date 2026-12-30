package textbooks.debugs.li.ui.selector

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import textbooks.debugs.li.R
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.model.SelectorRule
import textbooks.debugs.li.core.net.CrawlException
import textbooks.debugs.li.core.net.HttpFactory
import textbooks.debugs.li.core.net.HttpPageFetcher
import textbooks.debugs.li.core.parse.CatalogParser
import textbooks.debugs.li.core.parse.ChapterParser
import textbooks.debugs.li.core.selector.ImportResult
import textbooks.debugs.li.core.selector.SelectorTextCodec
import textbooks.debugs.li.data.prefs.AndroidSelectorStore
import textbooks.debugs.li.data.prefs.PrefsRepository
import textbooks.debugs.li.databinding.ActivitySelectorConfigBinding
import textbooks.debugs.li.util.ErrorMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * 选择器配置：已保存规则列表（切换/删除）、恢复默认、按域名 upsert 持久化、
 * 表单临时规则测试（不写入持久化），以及请求间隔设置。
 */
class SelectorConfigActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySelectorConfigBinding
    private lateinit var prefs: PrefsRepository
    private lateinit var store: AndroidSelectorStore
    private lateinit var adapter: RuleAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySelectorConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsRepository(this)
        store = AndroidSelectorStore(prefs)

        adapter = RuleAdapter(
            onSelect = { rule -> fillForm(rule) },
            onDelete = { rule ->
                store.deleteRule(rule.domain)
                refresh()
                Toast.makeText(this, R.string.selector_toast_deleted, Toast.LENGTH_SHORT).show()
            }
        )
        binding.ruleRecycler.adapter = adapter

        binding.intervalInput.setText(prefs.intervalMs.toString())

        binding.tutorialButton.setOnClickListener {
            startActivity(Intent(this, textbooks.debugs.li.ui.tutorial.TutorialActivity::class.java))
        }
        binding.importButton.setOnClickListener { showImportDialog() }
        binding.exportButton.setOnClickListener { showExportDialog() }
        binding.saveButton.setOnClickListener { saveRule() }
        binding.testButton.setOnClickListener { testSelectors() }
        binding.restoreButton.setOnClickListener {
            store.resetDefault()
            refresh()
            Toast.makeText(this, R.string.selector_toast_restored, Toast.LENGTH_SHORT).show()
        }

        refresh()
    }

    private fun refresh() {
        adapter.submit(store.load().rules)
    }

    private fun fillForm(rule: SelectorRule) {
        binding.domainInput.setText(rule.domain)
        binding.catalogListInput.setText(rule.catalogListSelector)
        binding.catalogItemInput.setText(rule.catalogItemSelector)
        binding.titleInput.setText(rule.titleSelector)
        binding.contentInput.setText(rule.contentSelector)
        binding.paragraphInput.setText(rule.paragraphSelector)
        binding.nextPageInput.setText(rule.nextPageSelector)
        binding.catalogPagerInput.setText(rule.catalogPagerSelector ?: "")
    }

    private fun saveRule() {
        val domain = binding.domainInput.text.toString().trim().lowercase()
        if (domain.isEmpty()) {
            Toast.makeText(this, R.string.selector_field_domain, Toast.LENGTH_SHORT).show()
            return
        }
        val rule = SelectorRule(
            domain = domain,
            catalogListSelector = binding.catalogListInput.text.toString().trim(),
            catalogItemSelector = binding.catalogItemInput.text.toString().trim(),
            titleSelector = binding.titleInput.text.toString().trim(),
            contentSelector = binding.contentInput.text.toString().trim(),
            paragraphSelector = binding.paragraphInput.text.toString().trim(),
            nextPageSelector = binding.nextPageInput.text.toString().trim(),
            catalogPagerSelector = binding.catalogPagerInput.text.toString().trim().ifBlank { null },
            builtIn = false
        )
        store.upsertRule(rule, domain)
        saveIntervalFromForm()
        refresh()
        Toast.makeText(this, R.string.selector_toast_saved, Toast.LENGTH_SHORT).show()
    }

    private fun saveIntervalFromForm() {
        val raw = binding.intervalInput.text.toString().trim()
        val parsed = raw.toLongOrNull() ?: PrefsRepository.DEFAULT_INTERVAL
        prefs.intervalMs = parsed
        binding.intervalInput.setText(prefs.intervalMs.toString())
    }

    /** 用表单临时规则拉取并解析，结果回显，不持久化。 */
    private fun testSelectors() {
        val url = binding.testUrlInput.text.toString().trim()
        if (url.isEmpty()) {
            Toast.makeText(this, R.string.toast_url_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val tempRule = SelectorRule(
            domain = binding.domainInput.text.toString().trim().lowercase(),
            catalogListSelector = binding.catalogListInput.text.toString().trim(),
            catalogItemSelector = binding.catalogItemInput.text.toString().trim(),
            titleSelector = binding.titleInput.text.toString().trim(),
            contentSelector = binding.contentInput.text.toString().trim(),
            paragraphSelector = binding.paragraphInput.text.toString().trim(),
            nextPageSelector = binding.nextPageInput.text.toString().trim(),
            catalogPagerSelector = binding.catalogPagerInput.text.toString().trim().ifBlank { null },
            builtIn = false
        )

        lifecycleScope.launch(Dispatchers.IO) {
            val echo = try {
                val settings = CrawlSettings(intervalMs = prefs.intervalMs)
                val client = HttpFactory.create(settings)
                val fetcher = HttpPageFetcher(client, settings)
                val page = fetcher.fetch(url, refererOf(url))

                val chapter = ChapterParser(tempRule).parse(page.html, page.url)
                if (chapter.paragraphs.isNotEmpty()) {
                    buildString {
                        appendLine(getString(R.string.selector_test_chapter_title, chapter.title))
                        appendLine(
                            getString(R.string.selector_test_chapter_paragraphs, chapter.paragraphs.size)
                        )
                        appendLine(
                            getString(
                                R.string.selector_test_next_url,
                                chapter.nextPageUrl ?: "—"
                            )
                        )
                    }
                } else {
                    val links = CatalogParser(tempRule).parse(page.html, page.url)
                    buildString {
                        appendLine(getString(R.string.selector_test_catalog_count, links.size))
                        val first = links.firstOrNull()
                        appendLine(
                            getString(R.string.selector_test_catalog_first, first?.title ?: "—")
                        )
                        first?.url?.let { appendLine(it) }
                    }
                }
            } catch (e: CrawlException) {
                ErrorMapper.map(resources, e.error, CrawlSettings().maxRetries)
            } catch (e: Throwable) {
                getString(R.string.err_unknown, e.message ?: "")
            }
            withContext(Dispatchers.Main) {
                binding.testResult.text = echo
            }
        }
    }

    // ---------- 批量导入 / 导出（v0.3） ----------

    private enum class Conflict { OVERWRITE, SKIP, RENAME }

    private fun showImportDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.selector_import_placeholder)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setSingleLine(false)
            minLines = 8
        }
        val scroll = ScrollView(this).apply { addView(input) }
        AlertDialog.Builder(this)
            .setTitle(R.string.selector_import_title)
            .setView(scroll)
            .setPositiveButton(R.string.selector_import_conflict_overwrite) { _, _ ->
                runImport(input.text.toString(), Conflict.OVERWRITE)
            }
            .setNeutralButton(R.string.selector_import_conflict_skip) { _, _ ->
                runImport(input.text.toString(), Conflict.SKIP)
            }
            .setNegativeButton(R.string.selector_import_conflict_rename) { _, _ ->
                runImport(input.text.toString(), Conflict.RENAME)
            }
            .show()
    }

    private fun runImport(text: String, conflict: Conflict) {
        val result = SelectorTextCodec.parse(text)
        if (result.rules.isEmpty()) {
            Toast.makeText(this, R.string.selector_import_empty, Toast.LENGTH_LONG).show()
            return
        }
        val existing = store.load().rules.associateBy { it.domain }
        var saved = 0
        var skipped = 0
        var pendingRenames = 0
        result.rules.forEach { rule ->
            val isConflict = existing.containsKey(rule.domain)
            when {
                !isConflict -> {
                    store.upsertRule(rule, rule.domain)
                    saved++
                }
                conflict == Conflict.OVERWRITE -> {
                    store.upsertRule(rule, rule.domain)
                    saved++
                }
                conflict == Conflict.SKIP -> skipped++
                conflict == Conflict.RENAME -> {
                    pendingRenames++
                    askRename(rule) {
                        saved++
                        pendingRenames--
                        if (pendingRenames == 0) showImportResult(result, saved, skipped)
                    }
                }
            }
        }
        refresh()
        if (pendingRenames == 0) showImportResult(result, saved, skipped)
    }

    private fun showImportResult(
        result: ImportResult,
        saved: Int,
        skipped: Int
    ) {
        val message = buildString {
            appendLine(getString(R.string.selector_import_summary, saved, skipped, result.errors.size))
            appendLine()
            appendLine(getString(R.string.selector_import_result_errors))
            if (result.errors.isEmpty()) {
                appendLine(getString(R.string.selector_import_result_none))
            } else {
                result.errors.forEach { appendLine("• $it") }
            }
            appendLine()
            appendLine(getString(R.string.selector_import_result_filled))
            val filled = result.blocks.filter { it.rule != null && it.filledFields.isNotEmpty() }
            if (filled.isEmpty()) {
                appendLine(getString(R.string.selector_import_result_none))
            } else {
                filled.forEach { block ->
                    val domain = block.rawDomain ?: block.rule!!.domain
                    appendLine("• $domain：${block.filledFields.joinToString("、")}")
                }
            }
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.selector_import_result_title)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun askRename(rule: SelectorRule, onDone: () -> Unit) {
        val edit = EditText(this).apply {
            setText("${rule.domain}-copy")
            hint = getString(R.string.selector_import_new_domain)
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.selector_import_conflict_title, rule.domain))
            .setView(edit)
            .setPositiveButton(R.string.selector_import_conflict_overwrite) { _, _ ->
                val newDomain = SelectorTextCodec.normalizeDomain(edit.text.toString())
                if (newDomain.isNotBlank()) {
                    store.upsertRule(rule.copy(domain = newDomain, builtIn = false), newDomain)
                }
                onDone()
                refresh()
            }
            .setNegativeButton(R.string.selector_import_conflict_skip) { _, _ -> onDone() }
            .show()
    }

    private fun showExportDialog() {
        val rules = store.load().rules
        val text = SelectorTextCodec.export(rules)
        val edit = EditText(this).apply {
            setText(text)
            setTextIsSelectable(true)
            isFocusable = false
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setSingleLine(false)
            minLines = 10
        }
        val scroll = ScrollView(this).apply { addView(edit) }
        AlertDialog.Builder(this)
            .setTitle(R.string.selector_export_title)
            .setView(scroll)
            .setPositiveButton(R.string.selector_copy) { _, _ ->
                val cm = getSystemService(ClipboardManager::class.java)
                cm.setPrimaryClip(ClipData.newPlainText("selectors", text))
                Toast.makeText(this, R.string.selector_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun refererOf(url: String): String? = try {
        val u = URL(url)
        "${u.protocol}://${u.host}/"
    } catch (_: Throwable) {
        null
    }
}

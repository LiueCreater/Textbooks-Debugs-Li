package textbooks.debugs.li.ui.main

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import textbooks.debugs.li.R
import textbooks.debugs.li.core.batch.PauseReason
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.databinding.ActivityMainBinding
import textbooks.debugs.li.ui.selector.SelectorConfigActivity
import textbooks.debugs.li.util.FileNameUtils
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val mainViewModel: MainViewModel by lazy {
        ViewModelProvider(this)[MainViewModel::class.java]
    }
    private val batchViewModel: BatchViewModel by lazy {
        ViewModelProvider(this)[BatchViewModel::class.java]
    }

    private lateinit var catalogAdapter: CatalogAdapter
    private lateinit var batchAdapter: BatchChapterAdapter

    /** 待导出本章的 chapterId；由列表条目点击写入，SAF 回调中消费。 */
    private var pendingChapterId: String? = null

    private val createDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri ?: return@registerForActivityResult
        mainViewModel.exportChapterTo(
            uri = uri,
            onSuccess = {
                Toast.makeText(this, R.string.toast_export_success, Toast.LENGTH_SHORT).show()
            },
            onFailure = {
                Toast.makeText(this, R.string.toast_share_temp_failed, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private val createMergedLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri ?: return@registerForActivityResult
        batchViewModel.exportMergedTo(
            uri = uri,
            onSuccess = {
                Toast.makeText(this, R.string.toast_export_success, Toast.LENGTH_SHORT).show()
            },
            onFailure = {
                Toast.makeText(this, R.string.toast_share_temp_failed, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private val createChapterLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val chapterId = pendingChapterId ?: return@registerForActivityResult
        uri ?: return@registerForActivityResult
        batchViewModel.exportChapterTo(
            chapterId = chapterId,
            uri = uri,
            onSuccess = {
                Toast.makeText(this, R.string.toast_export_success, Toast.LENGTH_SHORT).show()
            },
            onFailure = {
                Toast.makeText(this, R.string.toast_share_temp_failed, Toast.LENGTH_SHORT).show()
            }
        )
        pendingChapterId = null
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Snackbar.make(binding.root, R.string.batch_permission_hint, Snackbar.LENGTH_LONG).show()
        }
        batchViewModel.startBatch(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        catalogAdapter = CatalogAdapter { link -> onCatalogPick(link) }
        binding.catalogRecycler.adapter = catalogAdapter

        batchAdapter = BatchChapterAdapter(
            onSetStart = { link -> batchViewModel.pickAsStart(link) },
            onSetEnd = { link -> batchViewModel.pickAsEnd(link) },
            onExport = { state -> exportChapter(state.link, state.index) }
        )
        binding.batchRecycler.adapter = batchAdapter

        binding.crawlButton.setOnClickListener { mainViewModel.crawlChapter() }
        binding.catalogButton.setOnClickListener { mainViewModel.parseCatalog() }
        binding.selectorButton.setOnClickListener {
            startActivity(Intent(this, SelectorConfigActivity::class.java))
        }
        binding.cancelButton.setOnClickListener { mainViewModel.cancel() }
        binding.exportButton.setOnClickListener { launchExport() }
        binding.shareButton.setOnClickListener { share() }

        binding.modeGroup.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.modeRange -> switchBatch(BatchViewModel.MODE_RANGE)
                R.id.modeFull -> switchBatch(BatchViewModel.MODE_FULL)
                else -> switchSingle()
            }
        }

        binding.batchCatalogButton.setOnClickListener { batchViewModel.parseCatalog() }
        binding.startBatchButton.setOnClickListener { confirmAndStartBatch() }
        binding.stopBatchButton.setOnClickListener { batchViewModel.stopBatch(this) }
        binding.pauseBatchButton.setOnClickListener {
            val paused = batchViewModel.uiState.value.progress?.paused == true
            if (paused) batchViewModel.resumeBatch(this) else batchViewModel.pauseBatch(this)
        }
        binding.exportMergedButton.setOnClickListener { launchMergedExport() }
        binding.shareMergedButton.setOnClickListener { shareMerged() }

        binding.searchInput.addTextChangedListener(afterChanged { batchViewModel.onQueryChanged(it) })
        binding.clearSearchButton.setOnClickListener { batchViewModel.clearQuery() }
        binding.jumpButton.setOnClickListener { batchViewModel.jumpTo() }
        binding.autoResumeSwitch.setOnCheckedChangeListener { _, checked ->
            batchViewModel.setAutoResumeNetwork(checked)
        }

        bindBatchInputs()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                mainViewModel.uiState.collect { state -> render(state) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                batchViewModel.uiState.collect { state -> renderBatch(state) }
            }
        }
    }

    // ---------- 模式切换 ----------

    private fun switchSingle() {
        batchViewModel.setMode(BatchViewModel.MODE_SINGLE)
        binding.singlePanel.isVisible = true
        binding.batchPanel.isVisible = false
    }

    private fun switchBatch(mode: String) {
        batchViewModel.setMode(mode)
        binding.singlePanel.isVisible = false
        binding.batchPanel.isVisible = true
        binding.rangeInputs.isVisible = mode == BatchViewModel.MODE_RANGE
    }

    private fun bindBatchInputs() {
        binding.batchCatalogInput.addTextChangedListener(afterChanged {
            batchViewModel.onCatalogUrlChanged(it)
        })
        binding.startInput.addTextChangedListener(afterChanged {
            batchViewModel.onStartInputChanged(it)
        })
        binding.endInput.addTextChangedListener(afterChanged {
            batchViewModel.onEndInputChanged(it)
        })
    }

    private fun afterChanged(block: (String) -> Unit) =
        object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = block(s?.toString().orEmpty())
        }

    // ---------- 批量开始：合规二次确认 → 通知权限 → 服务 ----------

    private fun confirmAndStartBatch() {
        AlertDialog.Builder(this)
            .setTitle(R.string.batch_compliance_title)
            .setMessage(
                getString(
                    R.string.batch_compliance_body,
                    textbooks.debugs.li.data.prefs.PrefsRepository.DEFAULT_INTERVAL
                )
            )
            .setPositiveButton(R.string.batch_compliance_confirm) { _, _ -> requestNotificationAndStart() }
            .setNegativeButton(R.string.batch_compliance_cancel, null)
            .show()
    }

    private fun requestNotificationAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            batchViewModel.startBatch(this)
        }
    }

    // ---------- 单章渲染 ----------

    private fun render(state: MainUiState) {
        if (!binding.urlInput.isFocused) {
            binding.urlInput.setText(state.url)
        }
        binding.progressBar.isVisible = state.isLoading
        binding.statusText.text = state.statusText
        binding.pageProgress.text = state.pageProgress

        val content = state.result
        binding.resultCard.isVisible = content != null
        binding.exportButton.isEnabled = content != null
        binding.shareButton.isEnabled = content != null

        if (content != null) {
            binding.titleText.text = getString(R.string.main_result_title, content.title)
            binding.wordsText.text = getString(R.string.main_result_words, content.wordCount)
            binding.paragraphsText.text =
                getString(R.string.main_result_paragraphs, content.paragraphs.size)
            binding.pagesText.text = getString(R.string.main_result_pages, content.pageCount)
            binding.previewText.text = content.paragraphs.joinToString("\n\n")
        } else {
            binding.previewText.text = getString(R.string.main_preview_hint)
        }

        val error = state.errorMessage
        binding.errorText.isVisible = !error.isNullOrBlank()
        binding.errorText.text = error ?: ""

        catalogAdapter.submit(state.catalogItems)
        binding.catalogNote.isVisible = !state.fallbackNote.isNullOrBlank()
        binding.catalogNote.text = state.fallbackNote ?: ""
    }

    // ---------- 批量渲染 ----------

    private fun renderBatch(state: BatchUiState) {
        batchAdapter.submit(state.chapters)

        val progress = state.progress
        val paused = progress?.paused == true
        if (progress != null) {
            binding.batchProgressText.text =
                getString(R.string.batch_progress_format, progress.currentIndex + 1, progress.total)
            binding.batchCurrentTitle.text = progress.currentTitle ?: ""
            binding.batchCounts.text =
                getString(R.string.batch_counts_format, progress.success, progress.failed, progress.skipped)
            binding.batchProgressBar.max = progress.total.coerceAtLeast(1)
            binding.batchProgressBar.progress =
                (progress.success + progress.failed + progress.skipped).coerceAtMost(progress.total)
            binding.startBatchButton.isEnabled = !progress.running
            binding.stopBatchButton.isEnabled = progress.running || paused
            binding.pauseBatchButton.isEnabled = progress.running || paused
            binding.pauseBatchButton.text =
                getString(if (paused) R.string.batch_button_resume else R.string.batch_button_pause)
        } else {
            binding.batchProgressText.text = getString(R.string.batch_status_preparing)
            binding.batchCurrentTitle.text = ""
            binding.batchCounts.text = ""
            binding.batchProgressBar.progress = 0
            binding.startBatchButton.isEnabled = true
            binding.stopBatchButton.isEnabled = false
            binding.pauseBatchButton.isEnabled = false
            binding.pauseBatchButton.text = getString(R.string.batch_button_pause)
        }

        when {
            state.networkRestored -> {
                binding.networkBanner.isVisible = true
                binding.networkBanner.text = getString(R.string.batch_network_restored)
            }
            progress?.paused == true && progress.pauseReason == PauseReason.NETWORK_DOWN -> {
                binding.networkBanner.isVisible = true
                binding.networkBanner.text = getString(R.string.batch_paused_network_down)
            }
            else -> binding.networkBanner.isVisible = false
        }
        if (binding.autoResumeSwitch.isChecked != state.autoResumeNetwork) {
            binding.autoResumeSwitch.isChecked = state.autoResumeNetwork
        }
        binding.searchCountText.text = getString(R.string.batch_search_count, state.matchCount)

        state.pendingScrollIndex?.let { index ->
            (binding.batchRecycler.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager)
                ?.scrollToPosition(index)
            batchViewModel.consumePendingScroll()
        }

        state.jumpHint?.let { hint ->
            Toast.makeText(this, hint, Toast.LENGTH_SHORT).show()
            batchViewModel.consumeJumpHint()
        }

        binding.batchRangeMessage.isVisible = !state.rangeMessage.isNullOrBlank()
        binding.batchRangeMessage.text = state.rangeMessage ?: ""

        binding.batchErrorText.isVisible = !state.errorMessage.isNullOrBlank()
        binding.batchErrorText.text = state.errorMessage ?: ""
    }

    // ---------- 单章导出/分享 ----------

    private fun onCatalogPick(link: ChapterLink) {
        binding.urlInput.setText(link.url)
        mainViewModel.onUrlChanged(link.url)
    }

    private fun launchExport() {
        val content = mainViewModel.uiState.value.result ?: return
        val name = FileNameUtils.suggestedChapterFileName(
            content.title, System.currentTimeMillis()
        )
        createDocLauncher.launch(name)
    }

    private fun share() {
        val intent = mainViewModel.shareChapter() ?: return
        startActivity(Intent.createChooser(intent, getString(R.string.main_button_share)))
    }

    // ---------- 批量导出/分享 ----------

    private fun launchMergedExport() {
        val name = FileNameUtils.suggestedChapterFileName(
            getString(R.string.batch_merged_file_prefix), System.currentTimeMillis()
        )
        createMergedLauncher.launch(name)
    }

    private fun shareMerged() {
        batchViewModel.shareMerged { intent ->
            if (intent == null) {
                Toast.makeText(this, R.string.toast_share_temp_failed, Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent.createChooser(intent, getString(R.string.batch_button_share)))
            }
        }
    }

    private fun exportChapter(link: ChapterLink, index: Int) {
        pendingChapterId = textbooks.debugs.li.data.batch.BatchRepository.chapterIdOf(link, index)
        val name = FileNameUtils.suggestedChapterFileName(link.title, System.currentTimeMillis())
        createChapterLauncher.launch(name)
    }
}

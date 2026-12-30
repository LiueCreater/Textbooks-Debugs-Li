package textbooks.debugs.li.ui.main

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import textbooks.debugs.li.R
import textbooks.debugs.li.core.batch.BatchChapterState
import textbooks.debugs.li.core.batch.BatchProgress
import textbooks.debugs.li.core.catalog.CatalogFilter
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.model.CrawlResult
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.export.TxtExporter
import textbooks.debugs.li.core.range.RangeLocator
import textbooks.debugs.li.core.range.RangeResult
import textbooks.debugs.li.data.batch.BatchCrawlService
import textbooks.debugs.li.data.batch.BatchController
import textbooks.debugs.li.data.batch.BatchRepository
import textbooks.debugs.li.data.batch.ChapterStates
import textbooks.debugs.li.data.export.SafWriter
import textbooks.debugs.li.data.export.ShareHelper
import textbooks.debugs.li.data.prefs.PrefsRepository
import textbooks.debugs.li.util.ErrorMapper
import textbooks.debugs.li.util.FileNameUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 批量模式 UI 状态。 */
data class BatchUiState(
    val mode: String = "single",
    val catalogUrl: String = "",
    val startInput: String = "",
    val endInput: String = "",
    val chapters: List<BatchChapterState> = emptyList(),
    val query: String = "",
    val matchCount: Int = 0,
    val isParsing: Boolean = false,
    val rangeMessage: String? = null,
    val errorMessage: String? = null,
    val progress: BatchProgress? = null,
    val networkRestored: Boolean = false,
    val autoResumeNetwork: Boolean = false,
    val pendingScrollIndex: Int? = null,
    val jumpHint: String? = null
)

/**
 * 批量模式 ViewModel：目录解析、区间定位、启动/停止前台服务、合并导出与单章导出。
 * 与 [BatchController] 共享同一进度状态源；单章模式仍由 [MainViewModel] 负责。
 */
class BatchViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = BatchRepository(application)
    private val prefs = PrefsRepository(application)

    private val _uiState = MutableStateFlow(BatchUiState())
    val uiState: StateFlow<BatchUiState> = _uiState.asStateFlow()

    private var bookId: String? = null
    private var cachedAll: List<BatchChapterState> = emptyList()

    init {
        _uiState.update { it.copy(autoResumeNetwork = prefs.autoResumeNetwork) }
        viewModelScope.launch {
            BatchController.progress.collect { progress ->
                if (progress == null) return@collect
                _uiState.update { it.copy(progress = progress, chapters = refreshChapters()) }
            }
        }
        viewModelScope.launch {
            BatchController.networkRestored.collect { restored ->
                _uiState.update { it.copy(networkRestored = restored) }
            }
        }
    }

    fun onCatalogUrlChanged(url: String) {
        _uiState.update { it.copy(catalogUrl = url) }
    }

    fun onStartInputChanged(value: String) {
        _uiState.update { it.copy(startInput = value) }
    }

    fun onEndInputChanged(value: String) {
        _uiState.update { it.copy(endInput = value) }
    }

    fun setMode(mode: String) {
        _uiState.update { it.copy(mode = mode, rangeMessage = null, errorMessage = null) }
    }

    /** 解析目录并入库。 */
    fun parseCatalog() {
        val url = _uiState.value.catalogUrl.trim()
        if (url.isEmpty()) {
            _uiState.update { it.copy(errorMessage = getString(R.string.toast_url_empty)) }
            return
        }
        val bid = BatchRepository.bookIdOf(url)
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isParsing = true, errorMessage = null, rangeMessage = null) }
            val result = repo.parseCatalog(url, prefs.intervalMs)
            when (result) {
                is CrawlResult.Success -> {
                    repo.saveCatalog(bid, result.value)
                    bookId = bid
                    _uiState.update {
                        it.copy(isParsing = false, chapters = refreshChapters(), errorMessage = null)
                    }
                }
                is CrawlResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            errorMessage = ErrorMapper.map(
                                getApplication<Application>().resources,
                                result.error,
                                CrawlSettings().maxRetries
                            )
                        )
                    }
                }
            }
        }
    }

    /** 解析起点/终点，返回 0-based 区间与错误信息；二者互斥。 */
    private suspend fun resolvedRange(): Pair<IntRange?, String?> {
        val bid = bookId ?: return null to getString(R.string.batch_empty_catalog)
        val chapters = repo.loadChapters(bid)
        if (chapters.isEmpty()) return null to getString(R.string.batch_empty_catalog)
        val links = chapters.map { ChapterLink(it.title, it.url) }
        when (val r = RangeLocator.locate(
            links,
            _uiState.value.startInput.ifBlank { null },
            _uiState.value.endInput.ifBlank { null }
        )) {
            is RangeResult.Ok -> {
                val first = r.selection.chapters.firstOrNull()
                val last = r.selection.chapters.lastOrNull()
                val startPos = chapters.indexOfFirst { it.url == first?.url }
                val endPos = chapters.indexOfLast { it.url == last?.url }
                if (startPos < 0 || endPos < 0) {
                    return null to getString(R.string.batch_range_invalid, "")
                }
                r.selection.warnings.firstOrNull()?.let { warn ->
                    _uiState.update { it.copy(rangeMessage = warn) }
                }
                return (startPos..endPos) to null
            }
            is RangeResult.Invalid -> return null to getString(R.string.batch_range_invalid, r.message)
        }
    }

    /** 启动批量前台服务（合规弹窗与通知权限已在 Activity 侧完成）。 */
    fun startBatch(context: Context) {
        val bid = bookId
        if (bid == null) {
            _uiState.update { it.copy(errorMessage = getString(R.string.batch_empty_catalog)) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val chapters = repo.loadChapters(bid)
            if (chapters.isEmpty()) {
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(errorMessage = getString(R.string.batch_empty_catalog)) }
                }
                return@launch
            }

            var startPos = 0
            var endPos = chapters.lastIndex
            if (_uiState.value.mode == MODE_RANGE) {
                val (range, message) = resolvedRange()
                if (range == null) {
                    withContext(Dispatchers.Main) {
                        _uiState.update { it.copy(errorMessage = message) }
                    }
                    return@launch
                }
                startPos = range.first
                endPos = range.last
            }

            val intent = Intent(context, BatchCrawlService::class.java).apply {
                action = BatchCrawlService.ACTION_START
                putExtra(BatchCrawlService.EXTRA_BOOK_ID, bid)
                putExtra(BatchCrawlService.EXTRA_CATALOG_URL, _uiState.value.catalogUrl.trim())
                putExtra(BatchCrawlService.EXTRA_START_INDEX, startPos)
                putExtra(BatchCrawlService.EXTRA_END_INDEX, endPos)
                putExtra(BatchCrawlService.EXTRA_INTERVAL_MS, prefs.intervalMs)
                putExtra(
                    BatchCrawlService.EXTRA_MODE,
                    if (_uiState.value.mode == MODE_RANGE) BatchCrawlService.MODE_RANGE
                    else BatchCrawlService.MODE_FULL
                )
            }
            withContext(Dispatchers.Main) {
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }

    fun stopBatch(context: Context) {
        BatchController.stop()
        val intent = Intent(context, BatchCrawlService::class.java)
            .setAction(BatchCrawlService.ACTION_STOP)
        context.startService(intent)
    }

    /** 暂停批量抓取（用户手动）。 */
    fun pauseBatch(context: Context) {
        val intent = Intent(context, BatchCrawlService::class.java)
            .setAction(BatchCrawlService.ACTION_PAUSE)
        context.startService(intent)
    }

    /** 继续批量抓取。 */
    fun resumeBatch(context: Context) {
        val intent = Intent(context, BatchCrawlService::class.java)
            .setAction(BatchCrawlService.ACTION_RESUME)
        context.startService(intent)
    }

    /** 网络恢复后是否自动继续；写入偏好并同步状态。 */
    fun setAutoResumeNetwork(enabled: Boolean) {
        prefs.autoResumeNetwork = enabled
        _uiState.update { it.copy(autoResumeNetwork = enabled) }
    }

    // ---------- 目录搜索 / 跳转（纯内存过滤） ----------

    fun onQueryChanged(query: String) {
        _uiState.update { it.copy(query = query) }
        recomputeDisplay()
    }

    fun clearQuery() {
        _uiState.update { it.copy(query = "") }
        recomputeDisplay()
    }

    /** 按序号或「第N章」跳转；必要时先清除过滤再滚动到目标位置。 */
    fun jumpTo() {
        val q = _uiState.value.query.trim()
        val index = CatalogFilter.parseIndex(q)
        val target = index?.let { cachedAll.getOrNull(it - 1) }
        if (index == null || target == null) {
            _uiState.update { it.copy(jumpHint = getString(R.string.batch_jump_invalid)) }
            return
        }
        if (q.isNotBlank()) {
            _uiState.update { it.copy(query = "") }
            recomputeDisplay()
        }
        _uiState.update { it.copy(pendingScrollIndex = target.index) }
    }

    /** Activity 消费滚动位置后调用，避免重复滚动。 */
    fun consumePendingScroll() {
        _uiState.update { it.copy(pendingScrollIndex = null) }
    }

    /** 消费一次性跳转提示。 */
    fun consumeJumpHint() {
        _uiState.update { it.copy(jumpHint = null) }
    }

    private fun recomputeDisplay() {
        val q = _uiState.value.query.trim()
        val filtered = if (q.isEmpty()) {
            cachedAll
        } else {
            cachedAll.filter { CatalogFilter.matches(it.link, q) }
        }
        _uiState.update { it.copy(chapters = filtered, matchCount = filtered.size) }
    }

    /** 合并导出：区间内成功章取正文，其余写 Missing 占位，BOM 由 SafWriter 链路统一添加。 */
    fun exportMergedTo(uri: Uri, onSuccess: () -> Unit, onFailure: () -> Unit) {
        val bid = bookId ?: run { onFailure(); return }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val indices = exportIndices()
                val items = repo.exportItems(bid, indices)
                val text = TxtExporter.buildMultiTxt(
                    bookTitle = repo.getBookTitle(bid),
                    sourceUrl = _uiState.value.catalogUrl.trim(),
                    exportedAtEpochMs = System.currentTimeMillis(),
                    items = items
                )
                SafWriter.writeBytes(
                    getApplication<Application>().contentResolver,
                    uri,
                    TxtExporter.toUtf8BomBytes(text)
                )
                withContext(Dispatchers.Main) { onSuccess() }
            } catch (_: Throwable) {
                withContext(Dispatchers.Main) { onFailure() }
            }
        }
    }

    /** 合并导出后拉起系统分享；Intent 在 IO 线程构建后回调回主线程。 */
    fun shareMerged(onReady: (Intent?) -> Unit) {
        val bid = bookId
        if (bid == null) {
            onReady(null)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val intent = try {
                val indices = exportIndices()
                val items = repo.exportItems(bid, indices)
                val text = TxtExporter.buildMultiTxt(
                    bookTitle = repo.getBookTitle(bid),
                    sourceUrl = _uiState.value.catalogUrl.trim(),
                    exportedAtEpochMs = System.currentTimeMillis(),
                    items = items
                )
                val bytes = TxtExporter.toUtf8BomBytes(text)
                val name = FileNameUtils.suggestedChapterFileName(
                    getApplication<Application>().getString(R.string.batch_merged_file_prefix),
                    System.currentTimeMillis()
                )
                val file = ShareHelper.prepareTempFile(getApplication(), name, bytes)
                file?.let { ShareHelper.buildShareIntent(getApplication(), it) }
            } catch (_: Throwable) {
                null
            }
            withContext(Dispatchers.Main) { onReady(intent) }
        }
    }

    /** 导出单章（来自批量列表的「导出本章」）。 */
    fun exportChapterTo(
        chapterId: String,
        uri: Uri,
        onSuccess: () -> Unit,
        onFailure: () -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val content = repo.getContent(chapterId) ?: run {
                    withContext(Dispatchers.Main) { onFailure() }; return@launch
                }
                val text = TxtExporter.buildSingleTxt(
                    bookTitle = null,
                    chapter = content,
                    sourceUrl = content.sourceUrl,
                    exportedAtEpochMs = System.currentTimeMillis()
                )
                SafWriter.writeBytes(
                    getApplication<Application>().contentResolver,
                    uri,
                    TxtExporter.toUtf8BomBytes(text)
                )
                withContext(Dispatchers.Main) { onSuccess() }
            } catch (_: Throwable) {
                withContext(Dispatchers.Main) { onFailure() }
            }
        }
    }

    /** 设为起点/终点：回填章节 URL。 */
    fun pickAsStart(link: ChapterLink) {
        _uiState.update { it.copy(startInput = link.url) }
    }

    fun pickAsEnd(link: ChapterLink) {
        _uiState.update { it.copy(endInput = link.url) }
    }

    private suspend fun exportIndices(): List<Int> {
        val bid = bookId ?: return emptyList()
        val chapters = repo.loadChapters(bid)
        if (_uiState.value.mode != MODE_RANGE) {
            return chapters.indices.toList()
        }
        val (range, _) = resolvedRange()
        return range?.toList() ?: chapters.indices.toList()
    }

    private suspend fun refreshChapters(): List<BatchChapterState> {
        val bid = bookId ?: run {
            cachedAll = emptyList()
            return emptyList()
        }
        cachedAll = repo.loadChapters(bid).map { ch ->
            BatchChapterState(
                index = ch.index,
                link = ChapterLink(ch.title, ch.url),
                status = ChapterStates.toCore(ch.state),
                error = ch.errorMsg,
                wordCount = ch.wordCount
            )
        }
        recomputeDisplay()
        return _uiState.value.chapters
    }

    private fun getString(resId: Int, vararg args: Any): String =
        getApplication<Application>().getString(resId, *args)

    companion object {
        const val MODE_SINGLE = "single"
        const val MODE_RANGE = "range"
        const val MODE_FULL = "full"
    }
}

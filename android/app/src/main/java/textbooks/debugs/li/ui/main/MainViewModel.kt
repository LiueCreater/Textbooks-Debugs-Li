package textbooks.debugs.li.ui.main

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import textbooks.debugs.li.R
import textbooks.debugs.li.data.export.SafWriter
import textbooks.debugs.li.data.export.ShareHelper
import textbooks.debugs.li.data.prefs.AndroidSelectorStore
import textbooks.debugs.li.data.prefs.PrefsRepository
import textbooks.debugs.li.core.crawl.CatalogCrawler
import textbooks.debugs.li.core.crawl.ChapterCrawler
import textbooks.debugs.li.core.export.TxtExporter
import textbooks.debugs.li.core.model.ChapterContent
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.model.CrawlError
import textbooks.debugs.li.core.model.CrawlResult
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.net.HttpFactory
import textbooks.debugs.li.core.net.HttpPageFetcher
import textbooks.debugs.li.core.parse.UrlUtils
import textbooks.debugs.li.core.selector.SelectorDefaults
import textbooks.debugs.li.util.ErrorMapper
import textbooks.debugs.li.util.FileNameUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 主界面 UI 状态。 */
data class MainUiState(
    val url: String = "",
    val isLoading: Boolean = false,
    val statusText: String = "",
    val pageProgress: String = "",
    val result: ChapterContent? = null,
    val errorMessage: String? = null,
    val catalogItems: List<ChapterLink> = emptyList(),
    val fallbackNote: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PrefsRepository(application)
    private val store = AndroidSelectorStore(prefs)

    private val _uiState = MutableStateFlow(
        MainUiState(url = prefs.lastUrl.ifBlank { DEFAULT_URL })
    )
    val uiState: StateFlow<MainUiState> = _uiState

    private var crawlJob: Job? = null

    fun onUrlChanged(url: String) {
        _uiState.update { it.copy(url = url) }
    }

    /** 抓取当前章节页（单章串行，页间间隔取 prefs.intervalMs）。 */
    fun crawlChapter() {
        if (crawlJob?.isActive == true) return
        val trimmed = _uiState.value.url.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = getApplication<Application>().getString(R.string.toast_url_empty)) }
            return
        }
        prefs.lastUrl = trimmed

        val settings = buildSettings()
        val rule = SelectorDefaults.findRule(store.load().rules, trimmed)
        val fallbackNote = fallbackNoteFor(trimmed, rule.domain)

        val client = HttpFactory.create(settings)
        val fetcher = HttpPageFetcher(client, settings)
        val crawler = ChapterCrawler(
            fetcher = fetcher,
            settings = settings,
            intervalMs = settings.intervalMs
        )

        crawlJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    statusText = getApplication<Application>().getString(R.string.main_status_crawling),
                    pageProgress = "",
                    result = null,
                    errorMessage = null,
                    catalogItems = emptyList(),
                    fallbackNote = fallbackNote
                )
            }
            val result = crawler.crawl(
                startUrl = trimmed,
                rule = rule,
                onPage = { page, accumulated ->
                    _uiState.update {
                        it.copy(pageProgress = "第 $page 页 / 已累计 $accumulated 段")
                    }
                }
            )
            when (result) {
                is CrawlResult.Success -> _uiState.update {
                    it.copy(isLoading = false, result = result.value, statusText = "抓取完成")
                }
                is CrawlResult.Failure -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusText = "抓取失败",
                        errorMessage = mapError(result.error, settings)
                    )
                }
            }
        }
    }

    /** 辅助：解析目录页章节列表（不做全量批量抓取）。 */
    fun parseCatalog() {
        if (crawlJob?.isActive == true) return
        val trimmed = _uiState.value.url.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = getApplication<Application>().getString(R.string.toast_url_empty)) }
            return
        }
        prefs.lastUrl = trimmed

        val settings = buildSettings()
        val rule = SelectorDefaults.findRule(store.load().rules, trimmed)
        val fallbackNote = fallbackNoteFor(trimmed, rule.domain)

        val client = HttpFactory.create(settings)
        val fetcher = HttpPageFetcher(client, settings)
        val catalogCrawler = CatalogCrawler(
            fetcher = fetcher,
            settings = settings,
            intervalMs = settings.intervalMs
        )

        crawlJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    statusText = getApplication<Application>().getString(R.string.main_status_catalog),
                    pageProgress = "",
                    catalogItems = emptyList(),
                    errorMessage = null,
                    fallbackNote = fallbackNote
                )
            }
            val result = catalogCrawler.crawl(
                firstPageUrl = trimmed,
                rule = rule,
                onPage = { page, count ->
                    _uiState.update {
                        it.copy(pageProgress = "目录第 $page 页 / 共 $count 条")
                    }
                }
            )
            when (result) {
                is CrawlResult.Success -> _uiState.update {
                    it.copy(isLoading = false, catalogItems = result.value, statusText = "目录解析完成")
                }
                is CrawlResult.Failure -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        statusText = "目录解析失败",
                        errorMessage = mapError(result.error, settings)
                    )
                }
            }
        }
    }

    /** 取消当前抓取任务（Job.cancel）。 */
    fun cancel() {
        crawlJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = false,
                statusText = getApplication<Application>().getString(R.string.err_cancelled),
                pageProgress = ""
            )
        }
    }

    /** 导出到 SAF 选定的 URI；成功回调回主线程。 */
    fun exportChapterTo(uri: Uri, onSuccess: () -> Unit, onFailure: () -> Unit) {
        val content = _uiState.value.result ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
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

    /** 先生成 cacheDir/exports 临时文件，再拉起系统分享。 */
    fun shareChapter(): Intent? {
        val content = _uiState.value.result ?: return null
        val text = TxtExporter.buildSingleTxt(
            bookTitle = null,
            chapter = content,
            sourceUrl = content.sourceUrl,
            exportedAtEpochMs = System.currentTimeMillis()
        )
        val bytes = TxtExporter.toUtf8BomBytes(text)
        val name = FileNameUtils.suggestedChapterFileName(content.title, System.currentTimeMillis())
        val file = ShareHelper.prepareTempFile(getApplication(), name, bytes) ?: return null
        return ShareHelper.buildShareIntent(getApplication(), file)
    }

    // ---------- 内部辅助 ----------

    private fun buildSettings(): CrawlSettings {
        val interval = prefs.intervalMs.coerceAtLeast(PrefsRepository.MIN_INTERVAL)
        return CrawlSettings(
            intervalMs = interval,
            minIntervalMs = PrefsRepository.MIN_INTERVAL
        )
    }

    private fun fallbackNoteFor(url: String, ruleDomain: String): String? {
        val host = UrlUtils.domainOf(url) ?: return null
        return if (!host.equals(ruleDomain, ignoreCase = true)) {
            getApplication<Application>().getString(R.string.main_rule_fallback_note)
        } else {
            null
        }
    }

    private fun mapError(error: CrawlError, settings: CrawlSettings): String =
        ErrorMapper.map(
            res = getApplication<Application>().resources,
            error = error,
            maxRetries = settings.maxRetries
        )

    companion object {
        const val DEFAULT_URL = "https://www.wodushu.com/read/159403/48009699.html"
    }
}

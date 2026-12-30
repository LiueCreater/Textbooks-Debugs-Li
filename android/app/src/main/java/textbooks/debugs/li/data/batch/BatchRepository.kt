package textbooks.debugs.li.data.batch

import android.content.Context
import textbooks.debugs.li.core.batch.BatchStateMachine
import textbooks.debugs.li.core.export.TxtExporter.MultiExportItem
import textbooks.debugs.li.core.model.ChapterContent
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.model.CrawlResult
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.crawl.CatalogCrawler
import textbooks.debugs.li.core.crawl.ChapterCrawler
import textbooks.debugs.li.core.net.HttpFactory
import textbooks.debugs.li.core.net.HttpPageFetcher
import textbooks.debugs.li.core.parse.UrlUtils
import textbooks.debugs.li.core.selector.SelectorDefaults
import textbooks.debugs.li.data.db.AppDatabase
import textbooks.debugs.li.data.db.BookEntity
import textbooks.debugs.li.data.db.ChapterContentEntity
import textbooks.debugs.li.data.db.ChapterEntity
import textbooks.debugs.li.data.prefs.AndroidSelectorStore
import textbooks.debugs.li.data.prefs.PrefsRepository

/**
 * 批量爬取仓储：封装 Room DAO 与网络层（目录/章节爬虫、HTTP fetcher、选择器存储）。
 * 所有方法均为 suspend，调用方保证在 IO 调度器执行。
 */
class BatchRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = AppDatabase.get(appContext)
    private val bookDao = db.bookDao()
    private val chapterDao = db.chapterDao()
    private val contentDao = db.contentDao()

    private val prefs = PrefsRepository(appContext)
    private val store = AndroidSelectorStore(prefs)

    private fun ruleFor(url: String) = SelectorDefaults.findRule(store.load().rules, url)

    // ---------- 目录入库 ----------

    /** 确保书籍记录存在；已存在时保留既有成功/失败计数。 */
    suspend fun ensureBook(bookId: String, catalogUrl: String, title: String?, total: Int) {
        val now = System.currentTimeMillis()
        val existing = bookDao.getBook(bookId)
        bookDao.upsertBook(
            existing?.copy(
                sourceUrl = catalogUrl,
                title = title ?: existing.title,
                totalChapters = total,
                updatedAt = now
            ) ?: BookEntity(
                id = bookId,
                sourceUrl = catalogUrl,
                title = title,
                totalChapters = total,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    /** 用新目录覆盖章节列表；保留已存在章节的状态、重试次数、字数与错误信息。 */
    suspend fun saveCatalog(bookId: String, links: List<ChapterLink>) {
        val existing = chapterDao.listByBook(bookId).associateBy { it.chapterId }
        val now = System.currentTimeMillis()
        links.forEachIndexed { index, link ->
            val chapterId = chapterIdOf(link, index)
            val prev = existing[chapterId]
            chapterDao.upsertChapter(
                ChapterEntity(
                    chapterId = chapterId,
                    bookId = bookId,
                    index = index,
                    title = link.title,
                    url = link.url,
                    state = prev?.state ?: ChapterStates.PENDING,
                    retryCount = prev?.retryCount ?: 0,
                    errorMsg = prev?.errorMsg,
                    wordCount = prev?.wordCount ?: 0,
                    pageCount = prev?.pageCount ?: 0,
                    updatedAt = now
                )
            )
        }
        ensureBook(bookId, links.firstOrNull()?.url ?: "", null, links.size)
    }

    suspend fun loadChapters(bookId: String): List<ChapterEntity> = chapterDao.listByBook(bookId)

    suspend fun getBookTitle(bookId: String): String? = bookDao.getBook(bookId)?.title

    /** 把 DB 中已落库的章节状态回填进 core 状态机（断点续抓 seed）。 */
    suspend fun seedMachine(bookId: String, machine: BatchStateMachine) {
        chapterDao.listByBook(bookId).forEach { ch ->
            machine.seed(ch.index, ChapterStates.toCore(ch.state), ch.errorMsg, ch.wordCount)
        }
    }

    // ---------- 状态流转 ----------

    suspend fun markRunning(chapterId: String) {
        val ch = chapterDao.getChapter(chapterId) ?: return
        chapterDao.upsertChapter(
            ch.copy(state = ChapterStates.RUNNING, updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun markSuccess(chapterId: String, content: ChapterContent) {
        val ch = chapterDao.getChapter(chapterId) ?: return
        chapterDao.upsertChapter(
            ch.copy(
                state = ChapterStates.SUCCESS,
                wordCount = content.wordCount,
                pageCount = content.pageCount,
                errorMsg = null,
                updatedAt = System.currentTimeMillis()
            )
        )
        contentDao.upsertContent(
            ChapterContentEntity(
                chapterId = chapterId,
                title = content.title,
                paragraphs = content.paragraphs.joinToString("\n\n"),
                wordCount = content.wordCount,
                pageCount = content.pageCount,
                sourceUrl = content.sourceUrl,
                fetchedAt = System.currentTimeMillis()
            )
        )
        refreshCounts(ch.bookId)
    }

    suspend fun markFailed(chapterId: String, error: String) {
        val ch = chapterDao.getChapter(chapterId) ?: return
        chapterDao.upsertChapter(
            ch.copy(
                state = ChapterStates.FAILED,
                retryCount = ch.retryCount + 1,
                errorMsg = error,
                updatedAt = System.currentTimeMillis()
            )
        )
        refreshCounts(ch.bookId)
    }

    /**
     * 断网等网络类异常时把章节退回待抓：状态回 PENDING、清空错误信息，重试次数不增加、
     * 不标失败、不跳章；恢复后由状态机重新调度。
     */
    suspend fun requeue(chapterId: String) {
        val ch = chapterDao.getChapter(chapterId) ?: return
        chapterDao.upsertChapter(
            ch.copy(
                state = ChapterStates.PENDING,
                errorMsg = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun refreshCounts(bookId: String) {
        val all = chapterDao.listByBook(bookId)
        val success = all.count { it.state == ChapterStates.SUCCESS }
        val failed = all.count { it.state == ChapterStates.FAILED }
        bookDao.updateCounts(bookId, success, failed, System.currentTimeMillis())
    }

    // ---------- 导出取文 ----------

    suspend fun getContent(chapterId: String): ChapterContent? {
        val c = contentDao.getContent(chapterId) ?: return null
        return c.toChapterContent()
    }

    /** 导出区间内条目：成功且有正文 → Content；其余（含失败/跳过/待抓）→ Missing 占位。 */
    suspend fun exportItems(bookId: String, indices: List<Int>): List<MultiExportItem> {
        val all = chapterDao.listByBook(bookId).associateBy { it.index }
        return indices.mapNotNull { index ->
            val ch = all[index] ?: return@mapNotNull null
            val c = contentDao.getContent(ch.chapterId)
            if (ch.state == ChapterStates.SUCCESS && c != null) {
                MultiExportItem.Content(c.toChapterContent())
            } else {
                MultiExportItem.Missing(ch.index, ch.title, ch.url)
            }
        }
    }

    private fun ChapterContentEntity.toChapterContent(): ChapterContent {
        val paragraphs = paragraphs.split("\n\n").filter { it.isNotBlank() }
        return ChapterContent(
            title = title,
            paragraphs = paragraphs,
            pageCount = pageCount,
            sourceUrl = sourceUrl,
            wordCount = wordCount
        )
    }

    // ---------- 网络 ----------

    /** 解析目录（多页目录选择器翻页），返回章节链接列表。 */
    suspend fun parseCatalog(
        catalogUrl: String,
        intervalMs: Long
    ): CrawlResult<List<ChapterLink>> {
        val settings = CrawlSettings(intervalMs = intervalMs)
        val client = HttpFactory.create(settings)
        val fetcher = HttpPageFetcher(client, settings)
        val rule = ruleFor(catalogUrl)
        return CatalogCrawler(fetcher, settings, intervalMs = intervalMs)
            .crawl(catalogUrl, rule)
    }

    /** 抓取单章（章内分页自动合并）。 */
    suspend fun crawlChapter(
        link: ChapterLink,
        intervalMs: Long
    ): CrawlResult<ChapterContent> {
        val settings = CrawlSettings(intervalMs = intervalMs)
        val client = HttpFactory.create(settings)
        val fetcher = HttpPageFetcher(client, settings)
        val rule = ruleFor(link.url)
        return ChapterCrawler(fetcher, settings, intervalMs = intervalMs).crawl(link.url, rule)
    }

    companion object {

        fun bookIdOf(url: String): String {
            UrlUtils.extractBookId(url)?.let { return it }
            val host = UrlUtils.domainOf(url) ?: "unknown"
            val path = url.trimEnd('/').substringAfter(host, "")
            return "h_${host.hashCode()}_${path.hashCode()}"
        }

        fun chapterIdOf(link: ChapterLink, index: Int): String =
            UrlUtils.extractChapterId(link.url) ?: "ch_${index}_${link.url.hashCode()}"
    }
}

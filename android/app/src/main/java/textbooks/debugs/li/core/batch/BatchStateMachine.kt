package textbooks.debugs.li.core.batch

import textbooks.debugs.li.core.model.ChapterLink

/** 单章批量状态。 */
enum class ChapterStatus { PENDING, RUNNING, SUCCESS, FAILED, SKIPPED }

/** 暂停原因：用户手动暂停 / 网络断开自动暂停。 */
enum class PauseReason { USER, NETWORK_DOWN }

/** 单章状态机快照条目。 */
data class BatchChapterState(
    val index: Int,
    val link: ChapterLink,
    val status: ChapterStatus,
    val error: String? = null,
    val wordCount: Int = 0
)

/** 批量进度快照（计数由 states 实时统计）。 */
data class BatchProgress(
    val total: Int,
    val currentIndex: Int,
    val currentTitle: String?,
    val success: Int,
    val failed: Int,
    val skipped: Int,
    val pending: Int,
    val running: Boolean,
    val stopRequested: Boolean,
    val finished: Boolean,
    val chapters: List<BatchChapterState>,
    val paused: Boolean = false,
    val pauseReason: PauseReason? = null
)

/**
 * 批量抓取纯逻辑状态机：状态迁移、计数、待抓队列、停止标志、断点续抓预置。
 * 不涉及调度、网络与持久化，全部在主线程/调用方协程内同步操作。
 */
class BatchStateMachine {

    private val states: MutableList<BatchChapterState>
    private var stopRequested = false
    private var paused = false
    private var pauseReason: PauseReason? = null

    constructor(total: Int) {
        states = List(total.coerceAtLeast(0)) {
            BatchChapterState(it, ChapterLink("", ""), ChapterStatus.PENDING)
        }.toMutableList()
    }

    constructor(chapters: List<ChapterLink>) {
        states = chapters.mapIndexed { index, link ->
            BatchChapterState(index, link, ChapterStatus.PENDING)
        }.toMutableList()
    }

    /** 断点续抓预置：直接覆盖某章状态（不受正常迁移约束）。 */
    fun seed(index: Int, status: ChapterStatus, error: String? = null, wordCount: Int = 0) {
        if (!inRange(index)) return
        val link = states[index].link
        states[index] = BatchChapterState(index, link, status, error, wordCount)
    }

    fun markRunning(index: Int) {
        if (!inRange(index)) return
        val current = states[index]
        if (current.status == ChapterStatus.SUCCESS || current.status == ChapterStatus.SKIPPED) return
        states[index] = current.copy(status = ChapterStatus.RUNNING, error = null)
    }

    fun markSuccess(index: Int, wordCount: Int) {
        if (!inRange(index)) return
        val current = states[index]
        if (current.status == ChapterStatus.SUCCESS) return
        states[index] = current.copy(
            status = ChapterStatus.SUCCESS,
            error = null,
            wordCount = wordCount
        )
    }

    fun markFailed(index: Int, error: String) {
        if (!inRange(index)) return
        val current = states[index]
        if (current.status == ChapterStatus.SUCCESS || current.status == ChapterStatus.SKIPPED) return
        states[index] = current.copy(status = ChapterStatus.FAILED, error = error)
    }

    fun markSkipped(index: Int) {
        if (!inRange(index)) return
        val current = states[index]
        if (current.status == ChapterStatus.SUCCESS || current.status == ChapterStatus.SKIPPED) return
        states[index] = current.copy(status = ChapterStatus.SKIPPED, error = null)
    }

    fun requestStop() {
        stopRequested = true
        // 停止优先级高于暂停：停止时清掉暂停态，避免恢复逻辑与停止态冲突。
        paused = false
        pauseReason = null
    }

    fun isStopRequested(): Boolean = stopRequested

    /** 协作式暂停；已请求停止时暂停不生效。 */
    fun pause(reason: PauseReason) {
        if (stopRequested) return
        paused = true
        pauseReason = reason
    }

    /** 继续抓取；已请求停止时不恢复。 */
    fun resume() {
        if (stopRequested) return
        paused = false
        pauseReason = null
    }

    fun isPaused(): Boolean = paused

    fun pauseReason(): PauseReason? = pauseReason

    /** 网络异常回退：RUNNING/FAILED 回到 PENDING 并清空 error；retryCount 由仓储层维护。 */
    fun requeue(index: Int) {
        if (!inRange(index)) return
        val current = states[index]
        if (current.status != ChapterStatus.RUNNING && current.status != ChapterStatus.FAILED) return
        states[index] = current.copy(status = ChapterStatus.PENDING, error = null)
    }

    /**
     * 顺序返回下一个待处理 index：PENDING 始终优先；FAILED 仅在 [includeFailed] 时重试；
     * SUCCESS/SKIPPED/RUNNING 跳过；暂停态或无待处理项返回 null。
     */
    fun nextPendingIndex(includeFailed: Boolean = true): Int? {
        if (paused || stopRequested) return null
        states.forEach { state ->
            when (state.status) {
                ChapterStatus.PENDING -> return state.index
                ChapterStatus.FAILED -> if (includeFailed) return state.index
                else -> Unit
            }
        }
        return null
    }

    fun chapterState(index: Int): BatchChapterState = states[index]

    fun snapshot(
        currentIndex: Int = -1,
        currentTitle: String? = null,
        running: Boolean = false,
        finished: Boolean = false
    ): BatchProgress {
        val success = states.count { it.status == ChapterStatus.SUCCESS }
        val failed = states.count { it.status == ChapterStatus.FAILED }
        val skipped = states.count { it.status == ChapterStatus.SKIPPED }
        val pending = states.count { it.status == ChapterStatus.PENDING }
        return BatchProgress(
            total = states.size,
            currentIndex = currentIndex,
            currentTitle = currentTitle,
            success = success,
            failed = failed,
            skipped = skipped,
            pending = pending,
            running = running,
            stopRequested = stopRequested,
            finished = finished,
            chapters = states.toList(),
            paused = paused,
            pauseReason = pauseReason
        )
    }

    private fun inRange(index: Int): Boolean = index >= 0 && index < states.size
}

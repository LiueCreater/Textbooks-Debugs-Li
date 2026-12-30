package textbooks.debugs.li.data.batch

import textbooks.debugs.li.core.batch.BatchProgress
import textbooks.debugs.li.core.batch.PauseReason
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 批量爬取的共享状态源：UI（BatchViewModel）与前台服务（BatchCrawlService）观察同一实例。
 * 停止/暂停标志同时写入 core 状态机（见服务内循环），此处仅持有运行句柄、暂停原因与快照。
 *
 * v0.3：新增 pause/resume、networkRestored 状态与暂停原因透传。
 */
object BatchController {

    private val _progress = MutableStateFlow<BatchProgress?>(null)
    val progress: StateFlow<BatchProgress?> = _progress.asStateFlow()

    /** 网络是否已恢复（仅作 UI 提示，不自动恢复，除非偏好开启且原因是 NETWORK_DOWN）。 */
    private val _networkRestored = MutableStateFlow(false)
    val networkRestored: StateFlow<Boolean> = _networkRestored.asStateFlow()

    @Volatile
    var running: Boolean = false
        private set

    @Volatile
    var stopRequested: Boolean = false
        private set

    @Volatile
    var pauseReason: PauseReason? = null
        private set

    @Volatile
    private var currentJob: Job? = null

    fun attach(job: Job) {
        currentJob = job
        running = true
        stopRequested = false
        pauseReason = null
        _networkRestored.value = false
    }

    fun publish(progress: BatchProgress) {
        _progress.value = progress
    }

    /** 记录暂停原因；实际等待由服务内状态机循环执行。 */
    fun pause(reason: PauseReason) {
        if (stopRequested) return
        pauseReason = reason
    }

    /** 恢复抓取；停止请求未解除前不恢复。 */
    fun resume() {
        if (stopRequested) return
        pauseReason = null
        _networkRestored.value = false
    }

    /** 网络已恢复（onAvailable），供 UI 横幅提示。 */
    fun markNetworkRestored() {
        if (!stopRequested) _networkRestored.value = true
    }

    fun stop() {
        stopRequested = true
        pauseReason = null
        currentJob?.cancel()
    }

    fun detach() {
        running = false
        stopRequested = false
        pauseReason = null
        _networkRestored.value = false
        currentJob = null
        _progress.value = null
    }
}

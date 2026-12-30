package textbooks.debugs.li.data.batch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.ConnectivityManager.NetworkCallback
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import textbooks.debugs.li.R
import textbooks.debugs.li.core.batch.BatchProgress
import textbooks.debugs.li.core.batch.BatchStateMachine
import textbooks.debugs.li.core.batch.ChapterStatus
import textbooks.debugs.li.core.batch.PauseReason
import textbooks.debugs.li.core.model.ChapterLink
import textbooks.debugs.li.core.model.CrawlError
import textbooks.debugs.li.core.model.CrawlResult
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.net.NetworkClassifier
import textbooks.debugs.li.data.prefs.PrefsRepository
import textbooks.debugs.li.util.ErrorMapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 批量前台服务：串行循环抓取区间内章节，进度通知 + 暂停/继续/停止 Action，支持断点续抓。
 * 单章模式不经过本服务，仍走 MainViewModel 轻量协程路径。
 *
 * v0.3：手动暂停/继续、断网自动暂停（网络类异常回退待抓、不标失败不跳章）、
 * 网络恢复提示（可按偏好自动继续）。
 */
class BatchCrawlService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var repository: BatchRepository? = null
    private val prefs: PrefsRepository by lazy { PrefsRepository(this) }

    /** 供网络回调访问状态机；与 runBatch 内同一实例。 */
    @Volatile
    private var machineRef: BatchStateMachine? = null

    private var connectivityManager: ConnectivityManager? = null

    private val networkCallback = object : NetworkCallback() {
        override fun onAvailable(network: Network) = onNetworkAvailable()
        override fun onLost(network: Network) = onNetworkLost()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                BatchController.stop()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                pauseBatch(PauseReason.USER)
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                resumeBatch()
                return START_NOT_STICKY
            }
            else -> startBatch(intent ?: return START_NOT_STICKY)
        }
        return START_NOT_STICKY
    }

    private fun startBatch(intent: Intent) {
        val repo = BatchRepository(this).also { repository = it }
        val bookId = intent.getStringExtra(EXTRA_BOOK_ID) ?: return
        val startIndex = intent.getIntExtra(EXTRA_START_INDEX, -1)
        val endIndex = intent.getIntExtra(EXTRA_END_INDEX, -1)
        val intervalMs = intent.getLongExtra(EXTRA_INTERVAL_MS, PrefsRepository.DEFAULT_INTERVAL)
        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_FULL

        ensureChannel()
        registerNetworkCallback()
        startForeground(NOTIF_ID, buildNotification(null))

        val job: Job = scope.launch {
            runBatch(repo, bookId, startIndex, endIndex, intervalMs, mode)
        }
        BatchController.attach(job)
    }

    private suspend fun runBatch(
        repo: BatchRepository,
        bookId: String,
        startIndex: Int,
        endIndex: Int,
        intervalMs: Long,
        mode: String
    ) {
        val chapters = repo.loadChapters(bookId)
        if (chapters.isEmpty()) {
            finish(repo, bookId, finished = true)
            return
        }

        val links = chapters.map { ChapterLink(it.title, it.url) }
        val machine = BatchStateMachine(links)
        machineRef = machine
        repo.seedMachine(bookId, machine)

        val range = if (mode == MODE_RANGE && startIndex >= 0 && endIndex >= 0) {
            startIndex..endIndex
        } else {
            0..chapters.lastIndex
        }

        val maxRetries = CrawlSettings().maxRetries

        var index = range.first
        while (index <= range.last) {
            if (machine.isStopRequested()) break

            // 暂停等待：200ms 轮询，可被停止打断；暂停期间不发请求、不耗限速。
            while (machine.isPaused() && !machine.isStopRequested()) {
                delay(PAUSE_POLL_MS)
            }
            if (machine.isStopRequested()) break

            val ch = chapters.getOrNull(index)
            if (ch == null) { index++; continue }
            val state = machine.chapterState(index)

            when (state.status) {
                ChapterStatus.SUCCESS, ChapterStatus.SKIPPED -> { index++; continue }
                ChapterStatus.FAILED -> if (ch.retryCount >= maxRetries) { index++; continue }
                else -> Unit
            }

            machine.markRunning(index)
            repo.markRunning(ch.chapterId)
            publish(machine, index, ch.title, running = true)

            // 恢复后重新按区间限速。
            delay(intervalMs.coerceAtLeast(PrefsRepository.MIN_INTERVAL))

            val result = repo.crawlChapter(ChapterLink(ch.title, ch.url), intervalMs)
            when (result) {
                is CrawlResult.Success -> {
                    repo.markSuccess(ch.chapterId, result.value)
                    machine.markSuccess(index, result.value.wordCount)
                }
                is CrawlResult.Failure -> {
                    if (isNetworkFailure(result.error)) {
                        // 网络类异常：回退待抓、清错误、不计重试、不标失败、不跳章；
                        // 同轮等待网络恢复，恢复后 continue 同一 index 重试，不推进下标。
                        repo.requeue(ch.chapterId)
                        machine.requeue(index)
                        machine.pause(PauseReason.NETWORK_DOWN)
                        BatchController.pause(PauseReason.NETWORK_DOWN)
                        publish(machine, index, ch.title, running = false)
                        while (machine.isPaused() && !machine.isStopRequested()) {
                            delay(PAUSE_POLL_MS)
                        }
                        if (machine.isStopRequested()) break
                        continue
                    } else {
                        val msg = ErrorMapper.map(resources, result.error, maxRetries)
                        repo.markFailed(ch.chapterId, msg)
                        machine.markFailed(index, msg)
                    }
                }
            }

            if (machine.isStopRequested()) break

            // 章间间隔：失败时按 Retry-After 退避；下限 800ms；暂停期间不耗限速。
            if (!machine.isPaused()) {
                val backoff = when (result) {
                    is CrawlResult.Failure -> result.error.retryAfterSec?.let { it * 1000L }
                    else -> null
                } ?: intervalMs
                delay(backoff.coerceAtLeast(PrefsRepository.MIN_INTERVAL))
            }
            index++
        }

        finish(repo, bookId, finished = true)
    }

    // ---------- 暂停 / 继续 / 网络回调 ----------

    private fun pauseBatch(reason: PauseReason) {
        val machine = machineRef ?: return
        if (machine.isStopRequested()) return
        machine.pause(reason)
        BatchController.pause(reason)
        republish()
        refreshNotification()
    }

    private fun resumeBatch() {
        val machine = machineRef ?: return
        machine.resume()
        BatchController.resume()
        republish()
        refreshNotification()
    }

    /** 用状态机最新状态重发快照，保证通知 Action / 文案与暂停态一致。 */
    private fun republish() {
        val machine = machineRef ?: return
        val last = BatchController.progress.value
        val snapshot = machine.snapshot(
            currentIndex = last?.currentIndex ?: -1,
            currentTitle = last?.currentTitle,
            running = BatchController.running
        )
        BatchController.publish(snapshot)
    }

    private fun registerNetworkCallback() {
        connectivityManager =
            getSystemService(ConnectivityManager::class.java)?.also { cm ->
                cm.registerDefaultNetworkCallback(networkCallback)
            }
    }

    private fun unregisterNetworkCallback() {
        connectivityManager?.let { cm ->
            runCatching { cm.unregisterNetworkCallback(networkCallback) }
        }
        connectivityManager = null
    }

    private fun onNetworkAvailable() {
        if (!BatchController.running) return
        BatchController.markNetworkRestored()
        // 仅在偏好开启且暂停原因为断网时自动继续；否则提示用户手动继续。
        if (prefs.autoResumeNetwork && BatchController.pauseReason == PauseReason.NETWORK_DOWN) {
            machineRef?.let { it.resume(); BatchController.resume() }
            republish()
        }
        refreshNotification()
    }

    private fun onNetworkLost() {
        if (!BatchController.running) return
        machineRef?.pause(PauseReason.NETWORK_DOWN)
        BatchController.pause(PauseReason.NETWORK_DOWN)
        refreshNotification()
    }

    private fun isNetworkFailure(error: CrawlError): Boolean {
        if (error.kind == CrawlError.Kind.NETWORK) return true
        return NetworkClassifier.isNetworkError(error.cause) || NetworkClassifier.isNetworkError(error.message)
    }

    // ---------- 进度发布与通知 ----------

    private fun publish(
        machine: BatchStateMachine,
        currentIndex: Int,
        currentTitle: String?,
        running: Boolean
    ) {
        val snapshot = machine.snapshot(currentIndex = currentIndex, currentTitle = currentTitle, running = running)
        BatchController.publish(snapshot)
        notifyProgress(snapshot)
    }

    private suspend fun finish(repo: BatchRepository, bookId: String, finished: Boolean) {
        val chapters = repo.loadChapters(bookId)
        val links = chapters.map { ChapterLink(it.title, it.url) }
        val machine = BatchStateMachine(links)
        repo.seedMachine(bookId, machine)
        val snapshot = machine.snapshot(running = false, finished = finished)
        BatchController.publish(snapshot)
        notifyCompletion(snapshot.success, snapshot.failed, snapshot.skipped)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        BatchController.detach()
    }

    override fun onDestroy() {
        unregisterNetworkCallback()
        super.onDestroy()
    }

    // ---------- 通知 ----------

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.batch_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.batch_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(snapshot: BatchProgress?): android.app.Notification {
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, BatchCrawlService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val paused = snapshot?.paused == true
        val pauseIntent = PendingIntent.getService(
            this,
            if (paused) 2 else 1,
            Intent(this, BatchCrawlService::class.java)
                .setAction(if (paused) ACTION_RESUME else ACTION_PAUSE),
            PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = when {
            snapshot == null -> getString(R.string.batch_status_preparing)
            paused -> pausedReasonText(snapshot.pauseReason)
            else -> getString(
                R.string.batch_notif_text,
                snapshot.success,
                snapshot.failed,
                snapshot.skipped
            )
        }
        val title = if (snapshot != null && snapshot.total > 0) {
            getString(R.string.batch_notif_title, snapshot.currentIndex + 1, snapshot.total)
        } else {
            getString(R.string.batch_notif_title_idle)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(title)
            .setContentText(snapshot?.currentTitle ?: contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                R.drawable.ic_app_icon,
                getString(if (paused) R.string.batch_button_resume else R.string.batch_button_pause),
                pauseIntent
            )
            .addAction(R.drawable.ic_app_icon, getString(R.string.batch_button_stop), stopIntent)
            .build()
    }

    private fun pausedReasonText(reason: PauseReason?): String = when (reason) {
        PauseReason.NETWORK_DOWN -> getString(R.string.batch_paused_network_down)
        PauseReason.USER -> getString(R.string.batch_paused_user)
        null -> getString(R.string.batch_paused_generic)
    }

    private fun notifyProgress(snapshot: BatchProgress) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIF_ID, buildNotification(snapshot))
    }

    private fun refreshNotification() {
        BatchController.progress.value?.let { notifyProgress(it) }
    }

    private fun notifyCompletion(success: Int, failed: Int, skipped: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        val text = getString(R.string.batch_notif_done_text, success, failed, skipped)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(getString(R.string.batch_notif_done_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIF_ID_DONE, notification)
    }

    companion object {
        const val ACTION_START = "textbooks.debugs.li.action.START"
        const val ACTION_STOP = "textbooks.debugs.li.action.STOP"
        const val ACTION_PAUSE = "textbooks.debugs.li.action.PAUSE"
        const val ACTION_RESUME = "textbooks.debugs.li.action.RESUME"

        const val EXTRA_BOOK_ID = "bookId"
        const val EXTRA_CATALOG_URL = "catalogUrl"
        const val EXTRA_START_INDEX = "startIndex"
        const val EXTRA_END_INDEX = "endIndex"
        const val EXTRA_INTERVAL_MS = "intervalMs"
        const val EXTRA_MODE = "mode"

        const val MODE_RANGE = "range"
        const val MODE_FULL = "full"

        private const val PAUSE_POLL_MS = 200L

        private const val NOTIF_ID = 1001
        private const val NOTIF_ID_DONE = 1002
        private const val CHANNEL_ID = "batch_progress"
    }
}

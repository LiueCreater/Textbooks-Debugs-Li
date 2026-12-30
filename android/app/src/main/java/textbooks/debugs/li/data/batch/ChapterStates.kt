package textbooks.debugs.li.data.batch

import textbooks.debugs.li.core.batch.ChapterStatus

/** 章节状态在 DB 整型与 core 枚举之间的映射。 */
object ChapterStates {
    const val PENDING = 0
    const val RUNNING = 1
    const val SUCCESS = 2
    const val FAILED = 3
    const val SKIPPED = 4

    fun toCore(state: Int): ChapterStatus = when (state) {
        RUNNING -> ChapterStatus.RUNNING
        SUCCESS -> ChapterStatus.SUCCESS
        FAILED -> ChapterStatus.FAILED
        SKIPPED -> ChapterStatus.SKIPPED
        else -> ChapterStatus.PENDING
    }

    fun fromCore(status: ChapterStatus): Int = when (status) {
        ChapterStatus.RUNNING -> RUNNING
        ChapterStatus.SUCCESS -> SUCCESS
        ChapterStatus.FAILED -> FAILED
        ChapterStatus.SKIPPED -> SKIPPED
        ChapterStatus.PENDING -> PENDING
    }
}

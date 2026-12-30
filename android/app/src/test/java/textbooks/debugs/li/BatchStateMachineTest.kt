package textbooks.debugs.li

import textbooks.debugs.li.core.batch.BatchStateMachine
import textbooks.debugs.li.core.batch.ChapterStatus
import textbooks.debugs.li.core.model.ChapterLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchStateMachineTest {

    private fun links(n: Int): List<ChapterLink> =
        (0 until n).map { ChapterLink("第${it + 1}章", "https://www.wodushu.com/read/159403/${1000 + it}.html") }

    @Test
    fun `initial counts are all pending`() {
        val machine = BatchStateMachine(links(5))
        val snapshot = machine.snapshot()
        assertEquals(5, snapshot.total)
        assertEquals(0, snapshot.success)
        assertEquals(0, snapshot.failed)
        assertEquals(0, snapshot.skipped)
        assertEquals(5, snapshot.pending)
        assertFalse(snapshot.stopRequested)
        assertFalse(snapshot.finished)
    }

    @Test
    fun `marks running success failed skipped and counts reflect`() {
        val machine = BatchStateMachine(links(5))
        machine.markRunning(0)
        machine.markSuccess(0, 120)
        machine.markFailed(1, "boom")
        machine.markSkipped(2)

        val snapshot = machine.snapshot()
        assertEquals(1, snapshot.success)
        assertEquals(1, snapshot.failed)
        assertEquals(1, snapshot.skipped)
        assertEquals(2, snapshot.pending)
        assertEquals(120, machine.chapterState(0).wordCount)
        assertEquals("boom", machine.chapterState(1).error)
    }

    @Test
    fun `nextPendingIndex skips success skipped and retries failed by default`() {
        val machine = BatchStateMachine(links(5))
        machine.markSuccess(0, 100)
        machine.markFailed(1, "err")
        machine.markSkipped(2)

        assertEquals(1, machine.nextPendingIndex())
        assertEquals(3, machine.nextPendingIndex(includeFailed = false))
    }

    @Test
    fun `no pending index when all terminal`() {
        val machine = BatchStateMachine(links(3))
        machine.markSuccess(0, 10)
        machine.markSkipped(1)
        machine.markSuccess(2, 20)
        assertNull(machine.nextPendingIndex())
    }

    @Test
    fun `requestStop sets stop flag in snapshot`() {
        val machine = BatchStateMachine(links(3))
        machine.requestStop()
        assertTrue(machine.isStopRequested())
        assertTrue(machine.snapshot().stopRequested)
    }

    @Test
    fun `seed restores resume state and failed chapter is retryable`() {
        val machine = BatchStateMachine(10)
        machine.seed(0, ChapterStatus.SUCCESS, wordCount = 100)
        machine.seed(1, ChapterStatus.SUCCESS, wordCount = 90)
        machine.seed(2, ChapterStatus.SUCCESS, wordCount = 80)
        machine.seed(3, ChapterStatus.FAILED, error = "timeout")

        assertEquals(3, machine.nextPendingIndex())
        assertEquals(4, machine.nextPendingIndex(includeFailed = false))

        val snapshot = machine.snapshot(finished = false)
        assertEquals(3, snapshot.success)
        assertEquals(1, snapshot.failed)
        assertEquals(6, snapshot.pending)
    }

    @Test
    fun `finished flag passes through snapshot`() {
        val machine = BatchStateMachine(links(2))
        assertTrue(machine.snapshot(finished = true).finished)
    }

    @Test
    fun `success state cannot be overwritten by later marks`() {
        val machine = BatchStateMachine(links(2))
        machine.markSuccess(0, 50)
        machine.markFailed(0, "late error")
        machine.markSkipped(0)
        assertEquals(ChapterStatus.SUCCESS, machine.chapterState(0).status)
        assertEquals(50, machine.chapterState(0).wordCount)
    }
}

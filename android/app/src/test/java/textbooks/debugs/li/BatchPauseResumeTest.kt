package textbooks.debugs.li

import textbooks.debugs.li.core.batch.BatchStateMachine
import textbooks.debugs.li.core.batch.ChapterStatus
import textbooks.debugs.li.core.batch.PauseReason
import textbooks.debugs.li.core.model.ChapterLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchPauseResumeTest {

    private fun links(n: Int): List<ChapterLink> =
        (0 until n).map { ChapterLink("第${it + 1}章", "https://www.wodushu.com/read/159403/${1000 + it}.html") }

    @Test
    fun `pause marks paused and blocks pending queue without failing chapters`() {
        val machine = BatchStateMachine(links(5))
        machine.pause(PauseReason.USER)

        assertTrue(machine.isPaused())
        assertEquals(PauseReason.USER, machine.pauseReason())
        val snapshot = machine.snapshot()
        assertTrue(snapshot.paused)
        assertEquals(PauseReason.USER, snapshot.pauseReason)
        assertNull(machine.nextPendingIndex())

        // 暂停不把章节标 FAILED，状态仍为 PENDING
        assertEquals(ChapterStatus.PENDING, machine.chapterState(0).status)
        assertEquals(0, machine.snapshot().failed)
    }

    @Test
    fun `resume clears pause and queue continues from breakpoint`() {
        val machine = BatchStateMachine(links(5))
        machine.pause(PauseReason.NETWORK_DOWN)
        machine.resume()

        assertFalse(machine.isPaused())
        assertNull(machine.pauseReason())
        assertEquals(0, machine.nextPendingIndex())
    }

    @Test
    fun `requeue returns running or failed chapter to pending and clears error`() {
        val machine = BatchStateMachine(links(5))
        machine.markRunning(0)
        machine.markFailed(1, "boom")

        machine.requeue(0)
        machine.requeue(1)

        assertEquals(ChapterStatus.PENDING, machine.chapterState(0).status)
        assertEquals(ChapterStatus.PENDING, machine.chapterState(1).status)
        assertNull(machine.chapterState(1).error)
    }

    @Test
    fun `stop takes priority over pause and clears paused state`() {
        val machine = BatchStateMachine(links(5))
        machine.pause(PauseReason.NETWORK_DOWN)
        machine.requestStop()

        assertTrue(machine.isStopRequested())
        assertFalse(machine.isPaused())
        assertNull(machine.pauseReason())
        assertNull(machine.nextPendingIndex())
    }

    @Test
    fun `stop keeps already successful results and counts unchanged`() {
        val machine = BatchStateMachine(links(5))
        machine.markSuccess(0, 120)
        machine.markFailed(1, "err")
        machine.requestStop()

        val snapshot = machine.snapshot()
        assertEquals(1, snapshot.success)
        assertEquals(1, snapshot.failed)
        assertEquals(ChapterStatus.SUCCESS, machine.chapterState(0).status)
    }

    @Test
    fun `resume after stop does not restore`() {
        val machine = BatchStateMachine(links(3))
        machine.requestStop()
        machine.pause(PauseReason.USER)
        machine.resume()

        assertTrue(machine.isStopRequested())
        assertFalse(machine.isPaused())
    }
}

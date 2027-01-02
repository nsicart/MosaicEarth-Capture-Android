package app.mosaicearth.capture

import app.mosaicearth.capture.local_training.BrushSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrushScheduleTest {
    @Test
    fun growthStopsBeforeTheRunEndsForEveryBudget() {
        for (total in listOf(300, 750, 1500, 3000, 6000)) {
            val stop = BrushSchedule.growthStopIter(total)
            assertTrue("stop=$stop total=$total", stop in (total / 2) until total)
        }
    }

    @Test
    fun growthStopKeepsSixtyPercent() {
        assertEquals(900, BrushSchedule.growthStopIter(1500))
        assertEquals(1800, BrushSchedule.growthStopIter(3000))
        assertEquals(180, BrushSchedule.growthStopIter(300))
    }

    @Test
    fun refineEveryScalesWithBudgetAndClamps() {
        assertEquals(50, BrushSchedule.refineEvery(300))
        assertEquals(75, BrushSchedule.refineEvery(750))
        assertEquals(150, BrushSchedule.refineEvery(1500))
        assertEquals(200, BrushSchedule.refineEvery(3000))
        assertEquals(200, BrushSchedule.refineEvery(6000))
    }

    @Test
    fun exportEveryLeavesSeveralSnapshotsAndEndsOnTheFinalIteration() {
        for (total in listOf(300, 750, 1500, 3000, 6000)) {
            val step = BrushSchedule.exportEvery(total)
            assertTrue("step=$step total=$total", total % step == 0 && step >= 100)
            val snapshots = total / step
            assertTrue("snapshots=$snapshots total=$total", snapshots in 3..6)
        }
        assertEquals(500, BrushSchedule.exportEvery(1500))
        assertEquals(250, BrushSchedule.exportEvery(1000))
        assertEquals(100, BrushSchedule.exportEvery(300))
        assertEquals(997, BrushSchedule.exportEvery(997))
        assertEquals(1, BrushSchedule.exportEvery(0))
    }

    @Test
    fun degenerateBudgetDoesNotProduceZeroGrowthStop() {
        assertEquals(1, BrushSchedule.growthStopIter(0))
        assertEquals(50, BrushSchedule.refineEvery(0))
    }
}

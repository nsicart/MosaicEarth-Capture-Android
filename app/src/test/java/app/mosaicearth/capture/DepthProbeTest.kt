package app.mosaicearth.capture

import app.mosaicearth.capture.depth.DepthCamera
import app.mosaicearth.capture.depth.DepthProbe
import app.mosaicearth.capture.depth.DepthScan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DepthProbeTest {
    @Test
    fun depthStatsIgnoresZeroAndComputesMedian() {
        val stats = DepthProbe.depthStats(2, 2, intArrayOf(0, 1000, 2000, 3000))
        assertEquals(2, stats.width)
        assertEquals(2, stats.height)
        assertEquals(0.75f, stats.validRatio, 0.0001f)
        assertEquals(1000, stats.minMm)
        assertEquals(3000, stats.maxMm)
        assertEquals(2000, stats.medianMm)
    }

    @Test
    fun depthStatsHandlesOddCountAndWindow() {
        val stats = DepthProbe.depthStats(3, 1, intArrayOf(300, 100, 200))
        assertEquals(1f, stats.validRatio, 0.0001f)
        assertEquals(100, stats.minMm)
        assertEquals(300, stats.maxMm)
        assertEquals(200, stats.medianMm)

        val withZero = DepthProbe.depthStats(5, 1, intArrayOf(0, 300, 100, 200, 0))
        assertEquals(0.6f, withZero.validRatio, 0.0001f)
        assertEquals(200, withZero.medianMm)
    }

    @Test
    fun depthStatsAllInvalidIsZeroed() {
        val stats = DepthProbe.depthStats(2, 2, intArrayOf(0, 0, 0, 0))
        assertEquals(0f, stats.validRatio, 0.0001f)
        assertEquals(0, stats.minMm)
        assertEquals(0, stats.maxMm)
        assertEquals(0, stats.medianMm)
    }

    @Test
    fun depthScanKeepsOnlyDepthOutputCameras() {
        val depth = DepthCamera(
            id = "2",
            facing = DepthProbe.FACING_BACK,
            supportsDepthOutput = true,
            logicalMultiCamera = true,
            depth16Sizes = listOf("240×180"),
            supportsPointCloud = false,
            focalLengthMm = 3.5f,
        )
        val rgb = depth.copy(id = "0", supportsDepthOutput = false)
        val scan = DepthScan(listOf(rgb, depth))
        assertEquals(listOf("2"), scan.depthCameras.map { it.id })
        assertTrue(scan.hasDepthSensor)
        assertFalse(DepthScan(listOf(rgb)).hasDepthSensor)
        assertFalse(DepthScan(emptyList()).hasDepthSensor)
    }
}

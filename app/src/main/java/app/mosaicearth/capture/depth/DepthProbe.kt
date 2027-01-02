package app.mosaicearth.capture.depth

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A camera that advertises the Camera2 DEPTH_OUTPUT capability
 * (time-of-flight / LiDAR-class depth sensors on Android).
 */
data class DepthCamera(
    val id: String,
    val facing: Int,
    val supportsDepthOutput: Boolean,
    val logicalMultiCamera: Boolean,
    val depth16Sizes: List<String>,
    val supportsPointCloud: Boolean,
    val focalLengthMm: Float?,
)

data class DepthScan(val cameras: List<DepthCamera>) {
    val depthCameras: List<DepthCamera> get() = cameras.filter { it.supportsDepthOutput }
    val hasDepthSensor: Boolean get() = depthCameras.isNotEmpty()
}

data class DepthFrameStats(
    val width: Int,
    val height: Int,
    val validRatio: Float,
    val minMm: Int,
    val maxMm: Int,
    val medianMm: Int,
)

/**
 * Capability probe + one-frame DEPTH16 capture using Camera2. No depth data is
 * persisted; the probe only proves that a depth-capable stream can be opened.
 */
object DepthProbe {
    const val FACING_FRONT = CameraMetadata.LENS_FACING_FRONT
    const val FACING_BACK = CameraMetadata.LENS_FACING_BACK
    const val FACING_EXTERNAL = CameraMetadata.LENS_FACING_EXTERNAL

    fun scan(context: Context): DepthScan {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return DepthScan(emptyList())
        val ids = runCatching { manager.cameraIdList }.getOrDefault(emptyArray())
        val cameras = ids.mapNotNull { id ->
            runCatching {
                val chars = manager.getCameraCharacteristics(id)
                val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
                val depth = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT)
                val logical = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
                val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val sizes = map?.getOutputSizes(ImageFormat.DEPTH16)
                    ?.map { "${it.width}×${it.height}" }
                    .orEmpty()
                val pointCloud = map?.getOutputSizes(ImageFormat.DEPTH_POINT_CLOUD)?.isNotEmpty() == true
                DepthCamera(
                    id = id,
                    facing = chars.get(CameraCharacteristics.LENS_FACING) ?: -1,
                    supportsDepthOutput = depth,
                    logicalMultiCamera = logical,
                    depth16Sizes = sizes,
                    supportsPointCloud = pointCloud,
                    focalLengthMm = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull(),
                )
            }.getOrNull()
        }
        return DepthScan(cameras)
    }

    /**
     * Pure statistics over a DEPTH16 frame (millimetres, 0 = invalid).
     */
    fun depthStats(width: Int, height: Int, depthMm: IntArray): DepthFrameStats {
        require(width > 0 && height > 0) { "invalid depth size" }
        require(depthMm.size >= width * height) { "depth buffer too small" }
        val total = width * height
        val valid = IntArray(total)
        var count = 0
        var min = Int.MAX_VALUE
        var max = 0
        for (i in 0 until total) {
            val v = depthMm[i]
            if (v > 0) {
                valid[count++] = v
                if (v < min) min = v
                if (v > max) max = v
            }
        }
        if (count == 0) return DepthFrameStats(width, height, 0f, 0, 0, 0)
        java.util.Arrays.sort(valid, 0, count)
        return DepthFrameStats(
            width = width,
            height = height,
            validRatio = count.toFloat() / total.toFloat(),
            minMm = min,
            maxMm = max,
            medianMm = valid[count / 2],
        )
    }

    // Caller checks CAMERA permission before invoking; lint cannot see across the UI boundary.
    @SuppressLint("MissingPermission")
    suspend fun capture(context: Context, cameraId: String, timeoutMs: Long = 8_000L): DepthFrameStats =
        withContext(Dispatchers.IO) {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: throw IllegalStateException("Camera service unavailable")
            val chars = manager.getCameraCharacteristics(cameraId)
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val size = map?.getOutputSizes(ImageFormat.DEPTH16)
                ?.minByOrNull { it.width.toLong() * it.height }
                ?: throw IllegalStateException("Camera $cameraId has no DEPTH16 output")

            val deadline = System.currentTimeMillis() + timeoutMs
            fun remaining(): Long = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
            val thread = HandlerThread("depth-probe").also { it.start() }
            val handler = Handler(thread.looper)
            val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.DEPTH16, 2)
            val opened = CountDownLatch(1)
            val configured = CountDownLatch(1)
            val firstImage = CountDownLatch(1)
            var stats: DepthFrameStats? = null
            var failure: Throwable? = null
            var device: CameraDevice? = null
            var session: CameraCaptureSession? = null

            reader.setOnImageAvailableListener({ r ->
                val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    if (stats == null) {
                        stats = depthStats(image.width, image.height, readDepth(image))
                    }
                } catch (t: Throwable) {
                    if (failure == null) failure = t
                } finally {
                    image.close()
                    firstImage.countDown()
                }
            }, handler)

            try {
                manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        device = camera
                        opened.countDown()
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        if (failure == null) failure = IllegalStateException("Depth camera disconnected")
                        opened.countDown()
                        configured.countDown()
                        firstImage.countDown()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        if (failure == null) failure = IllegalStateException("Depth camera error $error")
                        opened.countDown()
                        configured.countDown()
                        firstImage.countDown()
                    }
                }, handler)

                if (!opened.await(remaining(), TimeUnit.MILLISECONDS)) {
                    throw IllegalStateException("Timed out opening depth camera")
                }
                failure?.let { throw it }
                val camera = device ?: throw IllegalStateException("Depth camera unavailable")

                val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                request.addTarget(reader.surface)

                camera.createCaptureSession(
                    listOf(reader.surface),
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(s: CameraCaptureSession) {
                            session = s
                            try {
                                s.setRepeatingRequest(request.build(), null, handler)
                            } catch (t: Throwable) {
                                failure = t
                                firstImage.countDown()
                            }
                            configured.countDown()
                        }

                        override fun onConfigureFailed(s: CameraCaptureSession) {
                            failure = IllegalStateException("Depth capture session failed")
                            configured.countDown()
                            firstImage.countDown()
                        }
                    },
                    handler,
                )

                if (!configured.await(remaining(), TimeUnit.MILLISECONDS)) {
                    throw IllegalStateException("Timed out configuring depth capture")
                }
                failure?.let { throw it }
                if (!firstImage.await(remaining(), TimeUnit.MILLISECONDS)) {
                    throw IllegalStateException("Timed out waiting for a depth frame")
                }
                failure?.let { throw it }
                stats ?: throw IllegalStateException("No depth frame received")
            } finally {
                runCatching { session?.close() }
                runCatching { device?.close() }
                runCatching { reader.close() }
                thread.quitSafely()
            }
        }

    private fun readDepth(image: Image): IntArray {
        val width = image.width
        val height = image.height
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val limit = buffer.limit()
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val rowStart = y * rowStride
            for (x in 0 until width) {
                val i = rowStart + x * 2
                if (i + 1 >= limit) break
                val lo = buffer.get(i).toInt() and 0xFF
                val hi = buffer.get(i + 1).toInt() and 0xFF
                out[y * width + x] = (hi shl 8) or lo
            }
        }
        return out
    }
}

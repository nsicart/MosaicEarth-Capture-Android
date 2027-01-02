package app.mosaicearth.capture

import app.mosaicearth.capture.viewer.SplatConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

class SplatConverterTest {
    private fun plyOf(vararg rows: FloatArray): File {
        val header = buildString {
            append("ply\nformat binary_little_endian 1.0\nelement vertex ${rows.size}\n")
            append("property float x\nproperty float y\nproperty float z\nproperty float opacity\n")
            append("property float scale_0\nproperty float scale_1\nproperty float scale_2\n")
            append("property float rot_0\nproperty float rot_1\nproperty float rot_2\nproperty float rot_3\n")
            append("property float f_dc_0\nproperty float f_dc_1\nproperty float f_dc_2\nend_header\n")
        }
        val file = File.createTempFile("splat", ".ply")
        val out = ByteBuffer.allocate(header.length + rows.size * 14 * 4).order(ByteOrder.LITTLE_ENDIAN)
        out.put(header.toByteArray(Charsets.US_ASCII))
        for (row in rows) for (v in row) out.putFloat(v)
        file.writeBytes(out.array())
        return file
    }

    @Test
    fun converts32ByteRecords() {
        val ply = plyOf(
            floatArrayOf(1f, 2f, 3f, 2f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0.5f, 0.5f, 0.5f),
            floatArrayOf(-1f, 0f, 0.5f, -2f, 1f, 1f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 0f),
        )
        val splat = File.createTempFile("splat", ".splat")
        assertEquals(2, SplatConverter.convert(ply, splat))
        val bytes = splat.readBytes()
        assertEquals(64, bytes.size)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1f, bb.getFloat(0), 1e-6f)
        assertEquals(2f, bb.getFloat(4), 1e-6f)
        assertEquals(3f, bb.getFloat(8), 1e-6f)
        assertEquals(1f, bb.getFloat(12), 1e-6f)
        // f_dc 0.5 → (0.5*C0+0.5)*255 ≈ 163
        assertEquals(163, bytes[24].toInt() and 0xFF)
        // opacity 2.0 → sigmoid ≈ 0.88 → 224
        assertEquals(225, bytes[27].toInt() and 0xFF)
        // quaternion (1,0,0,0) → (128,128,128,128)
        assertEquals(255, bytes[28].toInt() and 0xFF)
        ply.delete(); splat.delete()
    }

    @Test
    fun clampsNonFiniteScaleAndOpacity() {
        // exp(1000) overflows to Infinity; exp(-1000) underflows to 0. Neither may
        // leak a NaN/Inf float into the .splat record.
        val ply = plyOf(
            floatArrayOf(0f, 0f, 0f, -1000f, 1000f, 1000f, -1000f, 1f, 0f, 0f, 0f, 0f, 0f, 0f),
        )
        val splat = File.createTempFile("splatclamp", ".splat")
        assertEquals(1, SplatConverter.convert(ply, splat))
        val bytes = splat.readBytes()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertTrue(java.lang.Float.isFinite(bb.getFloat(12)))
        assertTrue(java.lang.Float.isFinite(bb.getFloat(16)))
        assertTrue(java.lang.Float.isFinite(bb.getFloat(20)))
        assertTrue(bb.getFloat(12) in 0f..1e6f)
        assertEquals(0, bytes[27].toInt() and 0xFF)
        ply.delete(); splat.delete()
    }

    @Test
    fun rejectsMissingProperties() {
        val bad = File.createTempFile("splat", ".ply")
        bad.writeText("ply\nformat binary_little_endian 1.0\nelement vertex 1\nproperty float x\nend_header\n")
        val splat = File.createTempFile("splat", ".splat")
        assertNull(SplatConverter.convert(bad, splat))
        bad.delete(); splat.delete()
    }

    @Test
    fun integerColorsAreAccepted() {
        val header = "ply\nformat binary_little_endian 1.0\nelement vertex 1\n" +
            "property float x\nproperty float y\nproperty float z\nproperty float opacity\n" +
            "property float scale_0\nproperty float scale_1\nproperty float scale_2\n" +
            "property float rot_0\nproperty float rot_1\nproperty float rot_2\nproperty float rot_3\n" +
            "property uchar red\nproperty int flags\n" +
            "property float f_dc_0\nproperty float f_dc_1\nproperty float f_dc_2\nend_header\n"
        val buf = ByteBuffer.allocate(header.length + 14 * 4 + 5).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(header.toByteArray())
        for (v in floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f)) buf.putFloat(v)
        buf.put(200.toByte())
        buf.putInt(-5)
        for (v in floatArrayOf(0f, 0f, 0f)) buf.putFloat(v)
        val ply = File.createTempFile("splatint", ".ply").apply { writeBytes(buf.array()) }
        val splat = File.createTempFile("splatint", ".splat")
        assertEquals(1, SplatConverter.convert(ply, splat))
        ply.delete(); splat.delete()
    }
}

package app.mosaicearth.capture.viewer

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Converts a binary little-endian 3D Gaussian Splatting PLY (Brush / MosaicEarth output) into
 * the compact 32-byte-per-splat .splat layout the web viewer also understands. The PLY stays
 * the lossless master file; .splat is a smaller copy for quick loading and sharing.
 */
object SplatConverter {
    private const val K_SH_C0 = 0.28209479177387814f

    private val SIZES = mapOf(
        "char" to 1, "int8" to 1,
        "uchar" to 1, "uint8" to 1,
        "short" to 2, "int16" to 2,
        "ushort" to 2, "uint16" to 2,
        "int" to 4, "int32" to 4,
        "uint" to 4, "uint32" to 4,
        "float" to 4, "float32" to 4,
        "double" to 8, "float64" to 8,
    )

    private val REQUIRED = listOf(
        "x", "y", "z", "opacity",
        "scale_0", "scale_1", "scale_2",
        "rot_0", "rot_1", "rot_2", "rot_3",
        "f_dc_0", "f_dc_1", "f_dc_2",
    )

    fun convert(ply: File, out: File): Int? = try {
        convertOrThrow(ply, out)
    } catch (_: Exception) {
        out.delete()
        null
    }

    private fun convertOrThrow(ply: File, out: File): Int {
        require(ply.isFile && ply.length() > 0) { "missing ply" }
        RandomAccessFile(ply, "r").use { raf ->
            val lines = readHeader(raf) ?: error("bad header")
            require(lines.firstOrNull() == "ply" && "end_header" in lines) { "bad header" }
            require(lines.any { it == "format binary_little_endian 1.0" }) { "not binary LE" }
            val vertexLine = lines.indexOfFirst { it.startsWith("element vertex ") }
            require(vertexLine >= 0) { "no vertex" }
            val count = lines[vertexLine].substringAfter("element vertex ").trim().toIntOrNull() ?: 0
            require(count > 0) { "empty" }
            val fields = lines.drop(vertexLine + 1)
                .takeWhile { !it.startsWith("element ") && it != "end_header" }
                .filter { it.startsWith("property ") }
            var offset = 0
            val layout = HashMap<String, Pair<Int, String>>()
            for (field in fields) {
                val parts = field.split(Regex("\\s+"))
                require(parts.size == 3 && parts[1] != "list") { "unsupported property: $field" }
                val size = SIZES[parts[1]] ?: error("unknown type ${parts[1]}")
                layout[parts[2]] = offset to parts[1]
                offset += size
            }
            require(offset > 0 && REQUIRED.all { it in layout }) { "missing gaussian properties" }
            val rowBytes = offset
            val dataStart = raf.filePointer
            require(dataStart + count.toLong() * rowBytes <= ply.length()) { "truncated" }

            val row = ByteArray(rowBytes)
            val record = ByteArray(32)
            val bb = ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN)
            val rb = ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN)

            fun num(name: String): Float {
                val (off, type) = layout.getValue(name)
                return when (type) {
                    "double", "float64" -> bb.getDouble(off).toFloat()
                    "float", "float32" -> bb.getFloat(off)
                    "char", "int8" -> bb.get(off).toFloat()
                    "uchar", "uint8" -> (bb.get(off).toInt() and 0xFF).toFloat()
                    "short", "int16" -> bb.getShort(off).toFloat()
                    "ushort", "uint16" -> (bb.getShort(off).toInt() and 0xFFFF).toFloat()
                    "int", "int32" -> bb.getInt(off).toFloat()
                    "uint", "uint32" -> (bb.getInt(off).toLong() and 0xFFFFFFFFL).toFloat()
                    else -> error("unsupported type $type")
                }
            }

            fun channel(dc: Float): Byte =
                ((dc * K_SH_C0 + 0.5f).coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toByte()

            fun quat(v: Double): Byte =
                (v * 128.0 + 128.0).coerceIn(0.0, 255.0).roundToInt().toByte()

            // exp() of a large log-scale would overflow to Infinity and poison the .splat
            // record; keep the linear scale finite and non-negative instead.
            fun scale(name: String): Float {
                val v = exp(num(name).toDouble()).toFloat()
                return if (v.isFinite()) v.coerceIn(0f, 1e6f) else 0f
            }

            fun finite(value: Float): Float = if (value.isFinite()) value else 0f

            val bos = BufferedOutputStream(FileOutputStream(out), 1 shl 20)
            var written = 0
            try {
                for (i in 0 until count) {
                    raf.readFully(row)
                    rb.putFloat(0, finite(num("x")))
                    rb.putFloat(4, finite(num("y")))
                    rb.putFloat(8, finite(num("z")))
                    rb.putFloat(12, scale("scale_0"))
                    rb.putFloat(16, scale("scale_1"))
                    rb.putFloat(20, scale("scale_2"))
                    rb.put(24, channel(num("f_dc_0")))
                    rb.put(25, channel(num("f_dc_1")))
                    rb.put(26, channel(num("f_dc_2")))
                    val rawOpacity = num("opacity")
                    val alpha = if (rawOpacity.isFinite()) 1.0f / (1.0f + exp(-rawOpacity)) else 0f
                    rb.put(27, (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toByte())
                    var qw = num("rot_0").toDouble()
                    var qx = num("rot_1").toDouble()
                    var qy = num("rot_2").toDouble()
                    var qz = num("rot_3").toDouble()
                    val len = sqrt(qw * qw + qx * qx + qy * qy + qz * qz)
                    if (len > 1e-8) {
                        qw /= len; qx /= len; qy /= len; qz /= len
                    } else {
                        qw = 1.0; qx = 0.0; qy = 0.0; qz = 0.0
                    }
                    rb.put(28, quat(qw))
                    rb.put(29, quat(qx))
                    rb.put(30, quat(qy))
                    rb.put(31, quat(qz))
                    bos.write(record)
                    written++
                }
            } finally {
                bos.close()
            }
            return written
        }
    }

    private fun readHeader(raf: RandomAccessFile): List<String>? {
        raf.seek(0)
        val lines = ArrayList<String>()
        val sb = StringBuilder()
        val one = ByteArray(1)
        var total = 0L
        while (total < (1L shl 20)) {
            if (raf.read(one) != 1) return null
            total++
            val c = one[0].toInt() and 0xFF
            when (c) {
                '\n'.code -> {
                    val line = sb.toString().trim()
                    sb.setLength(0)
                    lines.add(line)
                    if (line == "end_header") return lines
                }
                '\r'.code -> {}
                else -> sb.append(c.toChar())
            }
        }
        return null
    }
}

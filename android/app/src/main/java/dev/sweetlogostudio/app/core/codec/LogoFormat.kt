package dev.sweetlogostudio.app.core.codec

import android.graphics.Bitmap
import android.os.Build
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class ValidationResult(
    val valid: Boolean,
    val mode: String = "",
    val kinds: List<String> = emptyList(),
    val reason: String = "",
    val sha256: String = ""
)

object LogoFormat {
    const val BLOCK = 4096
    const val IMAGE_SIZE = 31_133_696
    const val IMAGE_BLOCKS = 7601
    const val HEADER_OFFSET = 0x4000
    const val HEADER_BLOCK = 4
    const val TABLE_END = 0x5000
    const val MAGIC = "LOGO!!!!"

    val PAIRS: List<Pair<Int, Int>> = listOf(
        5 to 1899,
        1904 to 1899,
        3803 to 1899,
        5702 to 1899
    )

    const val SLOT_BLOCKS = 1899
    const val SLOT_BYTES = SLOT_BLOCKS * BLOCK // 7,778,304
    const val BMP_WIDTH = 1080
    const val BMP_HEIGHT = 2400
    const val BMP_HEADER_SIZE = 54
    const val PIXEL_BYTES = BMP_WIDTH * BMP_HEIGHT * 3 // 7,776,000
    const val BMP_SIZE = BMP_HEADER_SIZE + PIXEL_BYTES // 7,776,054
    const val SLOT_TAIL_BYTES = SLOT_BYTES - BMP_SIZE // 2,250

    const val REF_HEADER_HEX =
        "424d36a776000000000036000000280000003804000060090000010018000000000000a7760000000000000000000000000000000000"
    const val DEVICE_96DPI_HEADER_HEX =
        "424d36a776000000000036000000280000003804000060090000010018000000000000000000c40e0000c40e00000000000000000000"
    const val DEVICE_72DPI_HEADER_HEX =
        "424d38a776000000000036000000280000003804000060090000010018000000000002a77600120b0000120b00000000000000000000"

    val REF_HEADER: ByteArray = hexToBytes(REF_HEADER_HEX)
    val DEVICE_96DPI_HEADER: ByteArray = hexToBytes(DEVICE_96DPI_HEADER_HEX)
    val DEVICE_72DPI_HEADER: ByteArray = hexToBytes(DEVICE_72DPI_HEADER_HEX)

    private val MAGIC_BYTES: ByteArray = MAGIC.toByteArray(Charsets.US_ASCII)
    private val TABLE_BYTES: ByteArray = buildTableBytes()

    private fun buildTableBytes(): ByteArray {
        val buf = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(MAGIC_BYTES)
        for ((offset, blocks) in PAIRS) {
            buf.putInt(offset)
            buf.putInt(blocks)
        }
        return buf.array()
    }

    fun defaultHeaderBlock(): ByteArray {
        val block = ByteArray(BLOCK)
        System.arraycopy(TABLE_BYTES, 0, block, 0, TABLE_BYTES.size)
        return block
    }

    fun hdrKind(header54: ByteArray): String {
        if (header54.size != BMP_HEADER_SIZE) return "bad"
        if (header54.contentEquals(REF_HEADER)) return "reference"
        if (header54.contentEquals(DEVICE_96DPI_HEADER)) return "device_96dpi"
        if (header54.contentEquals(DEVICE_72DPI_HEADER)) return "device_72dpi"

        // Structural match: BM, pixel offset 54, 40-byte BITMAPINFOHEADER, 1080x2400, 1 plane, 24bpp, BI_RGB
        val bb = ByteBuffer.wrap(header54).order(ByteOrder.LITTLE_ENDIAN)
        val b0 = header54[0].toInt() and 0xFF
        val b1 = header54[1].toInt() and 0xFF
        val bfOffBits = bb.getInt(10)
        val biSize = bb.getInt(14)
        val biWidth = bb.getInt(18)
        val biHeight = bb.getInt(22)
        val biPlanes = bb.getShort(26).toInt() and 0xFFFF
        val biBitCount = bb.getShort(28).toInt() and 0xFFFF
        val biCompression = bb.getInt(30)

        return if (
            b0 == 0x42 && b1 == 0x4D &&
            bfOffBits == BMP_HEADER_SIZE &&
            biSize == 40 &&
            biWidth == BMP_WIDTH &&
            biHeight == BMP_HEIGHT &&
            biPlanes == 1 &&
            biBitCount == 24 &&
            biCompression == 0
        ) {
            "other"
        } else {
            "bad"
        }
    }

    fun validate(file: File, strict: Boolean): ValidationResult {
        if (!file.exists() || !file.isFile) {
            return ValidationResult(valid = false, reason = "file not found")
        }
        val length = file.length()
        if (length != IMAGE_SIZE.toLong()) {
            return ValidationResult(valid = false, reason = "size $length, expected $IMAGE_SIZE")
        }

        val digest = MessageDigest.getInstance("SHA-256")
        val kinds = ArrayList<String>(PAIRS.size)
        val ioBuf = ByteArray(65536)

        BufferedInputStream(FileInputStream(file), 65536).use { input ->
            // 1. Pre-header zero region: 0x0000 .. 0x3FFF
            val preHeader = ByteArray(HEADER_OFFSET)
            readFully(input, preHeader)
            digest.update(preHeader)
            if (!isAllZero(preHeader)) {
                return ValidationResult(valid = false, reason = "bytes before 0x4000 are not zero")
            }

            // 2. Header block at 0x4000 .. 0x4FFF
            val headerBlock = ByteArray(TABLE_END - HEADER_OFFSET)
            readFully(input, headerBlock)
            digest.update(headerBlock)
            if (!startsWith(headerBlock, TABLE_BYTES)) {
                return ValidationResult(valid = false, reason = "magic or offset table differs")
            }
            if (!isAllZero(headerBlock, TABLE_BYTES.size, headerBlock.size)) {
                return ValidationResult(valid = false, reason = "bytes after the offset table are not zero")
            }

            // 3. Four contiguous BMP slots
            val bmpHeader = ByteArray(BMP_HEADER_SIZE)
            val tail = ByteArray(SLOT_TAIL_BYTES)
            for (i in PAIRS.indices) {
                readFully(input, bmpHeader)
                digest.update(bmpHeader)
                val kind = hdrKind(bmpHeader)
                if (kind == "bad") {
                    return ValidationResult(valid = false, reason = "slot $i is not a 1080x2400 24-bit BMP")
                }
                if (strict && kind == "other") {
                    return ValidationResult(valid = false, reason = "slot $i header is not an accepted header")
                }
                kinds.add(kind)

                var remaining = PIXEL_BYTES
                while (remaining > 0) {
                    val toRead = minOf(remaining, ioBuf.size)
                    readFully(input, ioBuf, toRead)
                    digest.update(ioBuf, 0, toRead)
                    remaining -= toRead
                }

                readFully(input, tail)
                digest.update(tail)
                if (!isAllZero(tail)) {
                    return ValidationResult(valid = false, reason = "slot $i tail is not zero")
                }
            }
        }

        val mode = if (kinds.all { it != "other" }) "strict" else "import"
        return ValidationResult(
            valid = true,
            mode = mode,
            kinds = kinds,
            reason = "",
            sha256 = bytesToHex(digest.digest())
        )
    }

    fun validateBytes(bytes: ByteArray, strict: Boolean): ValidationResult {
        if (bytes.size != IMAGE_SIZE) {
            return ValidationResult(valid = false, reason = "size ${bytes.size}, expected $IMAGE_SIZE")
        }
        if (!isAllZero(bytes, 0, HEADER_OFFSET)) {
            return ValidationResult(valid = false, reason = "bytes before 0x4000 are not zero")
        }
        for (i in TABLE_BYTES.indices) {
            if (bytes[HEADER_OFFSET + i] != TABLE_BYTES[i]) {
                return ValidationResult(valid = false, reason = "magic or offset table differs")
            }
        }
        if (!isAllZero(bytes, HEADER_OFFSET + TABLE_BYTES.size, TABLE_END)) {
            return ValidationResult(valid = false, reason = "bytes after the offset table are not zero")
        }

        val kinds = ArrayList<String>(PAIRS.size)
        for ((index, pair) in PAIRS.withIndex()) {
            val start = pair.first * BLOCK
            val end = start + pair.second * BLOCK
            val hdr = bytes.copyOfRange(start, start + BMP_HEADER_SIZE)
            val kind = hdrKind(hdr)
            if (kind == "bad") {
                return ValidationResult(valid = false, reason = "slot $index is not a 1080x2400 24-bit BMP")
            }
            if (strict && kind == "other") {
                return ValidationResult(valid = false, reason = "slot $index header is not an accepted header")
            }
            if (!isAllZero(bytes, start + BMP_SIZE, end)) {
                return ValidationResult(valid = false, reason = "slot $index tail is not zero")
            }
            kinds.add(kind)
        }

        val mode = if (kinds.all { it != "other" }) "strict" else "import"
        return ValidationResult(
            valid = true,
            mode = mode,
            kinds = kinds,
            reason = "",
            sha256 = sha256Hex(bytes)
        )
    }

    fun encodeSlotBmp(bitmap: Bitmap): ByteArray {
        var working = bitmap
        var mustRecycle = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && working.config == Bitmap.Config.HARDWARE) {
            working = working.copy(Bitmap.Config.ARGB_8888, false)
            mustRecycle = true
        } else if (working.config != Bitmap.Config.ARGB_8888) {
            working = working.copy(Bitmap.Config.ARGB_8888, false)
            mustRecycle = true
        }
        if (working.width != BMP_WIDTH || working.height != BMP_HEIGHT) {
            val scaled = Bitmap.createScaledBitmap(working, BMP_WIDTH, BMP_HEIGHT, true)
            if (mustRecycle) working.recycle()
            working = scaled
            mustRecycle = true
        }

        val pixels = IntArray(BMP_WIDTH * BMP_HEIGHT)
        try {
            working.getPixels(pixels, 0, BMP_WIDTH, 0, 0, BMP_WIDTH, BMP_HEIGHT)
        } finally {
            if (mustRecycle) working.recycle()
        }

        val out = ByteArray(BMP_SIZE)
        System.arraycopy(REF_HEADER, 0, out, 0, BMP_HEADER_SIZE)

        val rowBytes = BMP_WIDTH * 3
        for (y in 0 until BMP_HEIGHT) {
            val srcRow = (BMP_HEIGHT - 1 - y) * BMP_WIDTH
            var d = BMP_HEADER_SIZE + y * rowBytes
            for (x in 0 until BMP_WIDTH) {
                val argb = pixels[srcRow + x]
                out[d] = (argb and 0xFF).toByte()
                out[d + 1] = ((argb ushr 8) and 0xFF).toByte()
                out[d + 2] = ((argb ushr 16) and 0xFF).toByte()
                d += 3
            }
        }
        return out
    }

    fun decodeSlotBmp(bmp: ByteArray): Bitmap {
        require(bmp.size >= BMP_SIZE) { "BMP smaller than $BMP_SIZE bytes (${bmp.size})" }
        val kind = hdrKind(bmp.copyOfRange(0, BMP_HEADER_SIZE))
        require(kind != "bad") { "Not a valid 1080x2400 24-bit BMP" }

        val pixels = IntArray(BMP_WIDTH * BMP_HEIGHT)
        val rowBytes = BMP_WIDTH * 3
        for (y in 0 until BMP_HEIGHT) {
            var s = BMP_HEADER_SIZE + (BMP_HEIGHT - 1 - y) * rowBytes
            val d = y * BMP_WIDTH
            for (x in 0 until BMP_WIDTH) {
                val b = bmp[s].toInt() and 0xFF
                val g = bmp[s + 1].toInt() and 0xFF
                val r = bmp[s + 2].toInt() and 0xFF
                pixels[d + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                s += 3
            }
        }
        return Bitmap.createBitmap(BMP_WIDTH, BMP_HEIGHT, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, BMP_WIDTH, 0, 0, BMP_WIDTH, BMP_HEIGHT)
        }
    }

    fun buildLogoImage(
        slotGzFilesOrBytes: List<ByteArray>,
        headerBlock: ByteArray = defaultHeaderBlock(),
        outFile: File
    ): String {
        require(slotGzFilesOrBytes.size == PAIRS.size) {
            "Expected ${PAIRS.size} slots, got ${slotGzFilesOrBytes.size}"
        }
        require(headerBlock.size == BLOCK) {
            "Header block must be $BLOCK bytes, got ${headerBlock.size}"
        }
        require(startsWith(headerBlock, TABLE_BYTES) && isAllZero(headerBlock, TABLE_BYTES.size, BLOCK)) {
            "Header block magic, pair table, or zero padding is invalid"
        }

        val slotBmps = slotGzFilesOrBytes.mapIndexed { idx, rawOrGz ->
            val bmp = if (isGzipBytes(rawOrGz)) gzipDecompress(rawOrGz) else rawOrGz
            require(bmp.size == BMP_SIZE) {
                "Slot $idx BMP size ${bmp.size} != $BMP_SIZE"
            }
            val kind = hdrKind(bmp.copyOfRange(0, BMP_HEADER_SIZE))
            require(kind != "bad" && kind != "other") {
                "Slot $idx has unaccepted BMP header ($kind)"
            }
            bmp
        }

        outFile.parentFile?.mkdirs()
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp.${System.nanoTime()}")
        val digest = MessageDigest.getInstance("SHA-256")
        val preHeaderZeros = ByteArray(HEADER_OFFSET)
        val slotTailZeros = ByteArray(SLOT_TAIL_BYTES)

        try {
            BufferedOutputStream(FileOutputStream(tmpFile), 65536).use { out ->
                out.write(preHeaderZeros)
                digest.update(preHeaderZeros)

                out.write(headerBlock)
                digest.update(headerBlock)

                for (bmp in slotBmps) {
                    out.write(bmp)
                    digest.update(bmp)

                    out.write(slotTailZeros)
                    digest.update(slotTailZeros)
                }
                out.flush()
            }
            if (outFile.exists() && !outFile.delete()) {
                throw IllegalStateException("Cannot replace ${outFile.absolutePath}")
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }

        return bytesToHex(digest.digest())
    }

    fun reWrapSlotIfNeeded(slotBmp: ByteArray): ByteArray {
        require(slotBmp.size == BMP_SIZE) { "Slot size ${slotBmp.size} != $BMP_SIZE" }
        return when (hdrKind(slotBmp.copyOfRange(0, BMP_HEADER_SIZE))) {
            "reference", "device_96dpi", "device_72dpi" -> slotBmp
            "other" -> slotBmp.copyOf().also { copy ->
                System.arraycopy(REF_HEADER, 0, copy, 0, BMP_HEADER_SIZE)
            }
            else -> throw IllegalArgumentException("Slot is not a valid 1080x2400 24-bit BMP")
        }
    }

    fun extractSlotsFromImage(imageFile: File, rewrapOther: Boolean = true): List<ByteArray> {
        require(imageFile.length() == IMAGE_SIZE.toLong()) {
            "Image size ${imageFile.length()} != $IMAGE_SIZE"
        }
        val result = ArrayList<ByteArray>(PAIRS.size)
        RandomAccessFile(imageFile, "r").use { raf ->
            for ((off, _) in PAIRS) {
                raf.seek(off.toLong() * BLOCK)
                val slot = ByteArray(BMP_SIZE)
                raf.readFully(slot)
                result.add(if (rewrapOther) reWrapSlotIfNeeded(slot) else slot)
            }
        }
        return result
    }

    fun normalizeImageFile(src: File, dst: File): String? {
        if (!src.exists() || !src.isFile) return "File not found"
        val size = src.length()
        if (size < IMAGE_SIZE) {
            return "size $size bytes; a logo image is $IMAGE_SIZE bytes"
        }
        dst.parentFile?.mkdirs()
        if (size == IMAGE_SIZE.toLong()) {
            src.copyTo(dst, overwrite = true)
            return null
        }

        // Whole-partition dump: allowed only if every byte after IMAGE_SIZE is zero.
        val buf = ByteArray(65536)
        BufferedInputStream(FileInputStream(src), 65536).use { input ->
            BufferedOutputStream(FileOutputStream(dst), 65536).use { output ->
                var remaining = IMAGE_SIZE.toLong()
                while (remaining > 0) {
                    val toRead = minOf(remaining, buf.size.toLong()).toInt()
                    readFully(input, buf, toRead)
                    output.write(buf, 0, toRead)
                    remaining -= toRead
                }
                output.flush()
            }
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                if (!isAllZero(buf, 0, read)) {
                    dst.delete()
                    return "size $size bytes; a logo image is $IMAGE_SIZE bytes"
                }
            }
        }
        return null
    }

    fun gzipCompress(bytes: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream(bytes.size / 4)
        object : GZIPOutputStream(baos) {
            init {
                def.setLevel(Deflater.DEFAULT_COMPRESSION)
            }
        }.use { gz ->
            gz.write(bytes)
        }
        return baos.toByteArray()
    }

    fun gzipDecompress(bytes: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream(BMP_SIZE)
        GZIPInputStream(ByteArrayInputStream(bytes), 32768).use { gz ->
            val buf = ByteArray(32768)
            while (true) {
                val n = gz.read(buf)
                if (n < 0) break
                baos.write(buf, 0, n)
            }
        }
        return baos.toByteArray()
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return bytesToHex(digest)
    }

    fun sha256Hex(file: File): String {
        FileInputStream(file).use { return sha256Hex(it) }
    }

    fun sha256Hex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(65536)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
        return bytesToHex(digest.digest())
    }

    fun bytesToHex(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        val digits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Hex string must have even length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun isGzipBytes(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()

    private fun isAllZero(bytes: ByteArray, from: Int = 0, to: Int = bytes.size): Boolean {
        for (i in from until to) {
            if (bytes[i] != 0.toByte()) return false
        }
        return true
    }

    private fun startsWith(data: ByteArray, prefix: ByteArray): Boolean {
        if (data.size < prefix.size) return false
        for (i in prefix.indices) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }

    private fun readFully(input: InputStream, dest: ByteArray, len: Int = dest.size) {
        var offset = 0
        while (offset < len) {
            val n = input.read(dest, offset, len - offset)
            if (n < 0) throw EOFException("Unexpected EOF after $offset/$len bytes")
            offset += n
        }
    }
}

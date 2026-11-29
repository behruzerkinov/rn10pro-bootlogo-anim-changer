package dev.sweetlogostudio.app.core.anim

import org.junit.Assert.assertEquals
import org.junit.Test

class SniffMediaKindTest {
    private fun webp(flags: Int): ByteArray {
        val h = ByteArray(32)
        "RIFF".toByteArray().copyInto(h, 0)
        "WEBP".toByteArray().copyInto(h, 8)
        "VP8X".toByteArray().copyInto(h, 12)
        h[20] = flags.toByte()
        return h
    }

    @Test fun animatedWebpDetectedDespiteVideoMime() =
        assertEquals(MediaKind.AnimatedWebp, sniffMediaKind(webp(0x12), "video/mp4", "mp4"))

    @Test fun stillWebp() = assertEquals(MediaKind.Image, sniffMediaKind(webp(0x10), "image/webp", "webp"))

    @Test fun gif() = assertEquals(MediaKind.AnimatedGif, sniffMediaKind("GIF89a".toByteArray(), "", ""))

    @Test fun mp4ByFtyp() {
        val h = ByteArray(16)
        "ftypisom".toByteArray().copyInto(h, 4)
        assertEquals(MediaKind.Video, sniffMediaKind(h, "", ""))
    }

    @Test fun unknownImageMimeIsImage() = assertEquals(MediaKind.Image, sniffMediaKind(ByteArray(4), "image/png", "png"))
}

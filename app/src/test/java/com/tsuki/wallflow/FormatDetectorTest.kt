package com.tsuki.wallflow

import com.tsuki.wallflow.data.FormatDetector
import com.tsuki.wallflow.data.WallpaperType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FormatDetectorTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun file(name: String, vararg header: Int): File {
        val f = tmp.newFile(name)
        f.writeBytes(header.map { it.toByte() }.toByteArray())
        return f
    }

    @Test fun detectsGifByMagicBytes() {
        val f = file("a.bin", 'G'.code, 'I'.code, 'F'.code, '8'.code, '9'.code, 'a'.code, 0, 0, 0, 0, 0, 0, 0, 0)
        assertEquals(WallpaperType.GIF, FormatDetector.detect(f))
    }

    @Test fun detectsPngAndJpeg() {
        assertEquals(WallpaperType.IMAGE, FormatDetector.detect(file("a.bin", 0x89, 'P'.code, 'N'.code, 'G'.code, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
        assertEquals(WallpaperType.IMAGE, FormatDetector.detect(file("b.bin", 0xFF, 0xD8, 0xFF, 0xE0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
    }

    @Test fun detectsAnimatedWebpFromAnimChunk() {
        val header = IntArray(20)
        "RIFF".forEachIndexed { i, c -> header[i] = c.code }
        "WEBP".forEachIndexed { i, c -> header[8 + i] = c.code }
        "ANIM".forEachIndexed { i, c -> header[12 + i] = c.code }
        assertEquals(WallpaperType.ANIMATED_WEBP, FormatDetector.detect(file("c.bin", *header)))
    }

    @Test fun detectsMp4AndWebm() {
        val mp4 = IntArray(16)
        "ftyp".forEachIndexed { i, c -> mp4[4 + i] = c.code }
        assertEquals(WallpaperType.VIDEO, FormatDetector.detect(file("d.bin", *mp4)))
        assertEquals(WallpaperType.VIDEO, FormatDetector.detect(file("e.bin", 0x1A, 0x45, 0xDF, 0xA3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
    }

    @Test fun fallsBackToExtension() {
        assertEquals(WallpaperType.VIDEO, FormatDetector.byExtension("clip.WEBM"))
        assertEquals(WallpaperType.GIF, FormatDetector.byExtension("loop.gif"))
        assertNull(FormatDetector.byExtension("notes.txt"))
    }

    @Test fun rejectsUnsupportedFile() {
        assertNull(FormatDetector.detect(file("notes.txt", 'h'.code, 'e'.code, 'l'.code, 'l'.code, 'o'.code, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
    }
}

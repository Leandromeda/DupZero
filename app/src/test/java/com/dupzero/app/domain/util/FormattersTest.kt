package com.dupzero.app.domain.util

import com.dupzero.app.domain.model.FileCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `formats bytes cleanly in Portuguese locale`() {
        assertEquals("0 B", Formatters.formatBytes(0))
        assertEquals("512 B", Formatters.formatBytes(512))
        assertEquals("1 KB", Formatters.formatBytes(1024))
        assertEquals("1,5 MB", Formatters.formatBytes(1_572_864))
    }

    @Test
    fun `categorizes files by mime or extension`() {
        assertEquals(FileCategory.IMAGES, FileCategory.fromMimeAndName("image/jpeg", "a.jpg"))
        assertEquals(FileCategory.VIDEOS, FileCategory.fromMimeAndName(null, "clip.MP4"))
        assertEquals(FileCategory.AUDIO, FileCategory.fromMimeAndName("audio/mpeg", "song.mp3"))
        assertEquals(FileCategory.DOCUMENTS, FileCategory.fromMimeAndName("application/pdf", "nota.pdf"))
        assertEquals(FileCategory.OTHERS, FileCategory.fromMimeAndName("application/octet-stream", "blob.dat"))
    }
}

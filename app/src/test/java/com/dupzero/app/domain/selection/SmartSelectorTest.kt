package com.dupzero.app.domain.selection

import com.dupzero.app.domain.model.DuplicateGroup
import com.dupzero.app.domain.model.FileCategory
import com.dupzero.app.domain.model.KeepStrategy
import com.dupzero.app.domain.model.ScannedFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSelectorTest {

    private fun sampleFile(id: String, path: String, modifiedMs: Long) = ScannedFile(
        id = id,
        name = "IMG_001.jpg",
        displayPath = path,
        sizeBytes = 50_000L,
        lastModifiedMs = modifiedMs,
        mimeType = "image/jpeg",
        category = FileCategory.IMAGES,
        contentUri = "content://media/$id"
    )

    private val group = DuplicateGroup(
        id = "g1",
        sha256 = "abc",
        fileSizeBytes = 50_000L,
        category = FileCategory.IMAGES,
        files = listOf(
            sampleFile("f_whatsapp", "Android/media/com.whatsapp/WhatsApp Images", 1000L),
            sampleFile("f_camera", "DCIM/Camera", 2000L),
            sampleFile("f_download", "Download", 3000L)
        )
    )

    @Test
    fun `keep oldest keeps oldest copy and marks newer ones`() {
        val selected = SmartSelector.selectDuplicates(listOf(group), KeepStrategy.KEEP_OLDEST)
        assertFalse("f_whatsapp" in selected)
        assertTrue("f_camera" in selected)
        assertTrue("f_download" in selected)
        assertEquals(2, selected.size)
    }

    @Test
    fun `keep newest keeps newest copy and marks older ones`() {
        val selected = SmartSelector.selectDuplicates(listOf(group), KeepStrategy.KEEP_NEWEST)
        assertFalse("f_download" in selected)
        assertTrue("f_whatsapp" in selected)
        assertTrue("f_camera" in selected)
    }

    @Test
    fun `keep shortest path prioritizes DCIM Camera over WhatsApp and Download`() {
        val keeper = SmartSelector.pickKeeper(group, KeepStrategy.KEEP_SHORTEST_PATH)
        assertEquals("f_camera", keeper.id)
        val selected = SmartSelector.selectDuplicates(listOf(group), KeepStrategy.KEEP_SHORTEST_PATH)
        assertFalse("f_camera" in selected)
        assertEquals(2, selected.size)
    }
}

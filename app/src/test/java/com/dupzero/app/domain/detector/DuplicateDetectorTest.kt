package com.dupzero.app.domain.detector

import com.dupzero.app.domain.hash.FileHasher
import com.dupzero.app.domain.hash.JavaFileContentReader
import com.dupzero.app.domain.model.FileCategory
import com.dupzero.app.domain.model.ScanConfig
import com.dupzero.app.domain.model.ScanStage
import com.dupzero.app.domain.model.ScannedFile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DuplicateDetectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val detector = DuplicateDetector(FileHasher(JavaFileContentReader()))

    private fun createTempScannedFile(
        relativeName: String,
        bytes: ByteArray,
        modifiedMs: Long = 1_700_000_000_000L,
        category: FileCategory = FileCategory.DOCUMENTS
    ): ScannedFile {
        val file = File(tempFolder.root, relativeName)
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
        return ScannedFile(
            id = "file:${file.absolutePath}",
            name = file.name,
            displayPath = file.parentFile?.name ?: "root",
            sizeBytes = bytes.size.toLong(),
            lastModifiedMs = modifiedMs,
            mimeType = "application/octet-stream",
            category = category,
            contentUri = file.toURI().toString(),
            filePath = file.absolutePath
        )
    }

    @Test
    fun `detects exact duplicates across different names and folders`() = runTest {
        val payload = ByteArray(20_000) { (it % 251).toByte() }
        val uniquePayload = ByteArray(20_000) { ((it + 7) % 251).toByte() }

        val f1 = createTempScannedFile("DCIM/photo_1.jpg", payload, 1000L, FileCategory.IMAGES)
        val f2 = createTempScannedFile("Download/copy_photo.jpg", payload, 2000L, FileCategory.IMAGES)
        val f3 = createTempScannedFile("WhatsApp/IMG_99.jpg", payload, 3000L, FileCategory.IMAGES)
        val f4 = createTempScannedFile("DCIM/other.jpg", uniquePayload, 4000L, FileCategory.IMAGES)

        val stages = mutableListOf<ScanStage>()
        val summary = detector.detect(
            files = listOf(f1, f2, f3, f4),
            config = ScanConfig(minFileSizeBytes = 1024L)
        ) { progress ->
            stages.add(progress.stage)
        }

        assertEquals(4, summary.totalFilesScanned)
        assertEquals(1, summary.duplicateGroups.size)
        val group = summary.duplicateGroups.first()
        assertEquals(3, group.copyCount)
        assertEquals(40_000L, group.wastedBytes)
        assertTrue(stages.contains(ScanStage.COMPLETED))
    }

    @Test
    fun `rejects files with identical head middle and tail windows but different byte inside`() = runTest {
        val size = 64 * 1024
        val bytesA = ByteArray(size) { 0x2A }
        val bytesB = ByteArray(size) { 0x2A }
        // Modify a byte outside head (0..4095), middle (~30720..34815), and tail (~61440..65535)
        bytesB[10_000] = 0x7F

        val fA = createTempScannedFile("a.bin", bytesA)
        val fB = createTempScannedFile("b.bin", bytesB)

        val summary = detector.detect(
            files = listOf(fA, fB),
            config = ScanConfig(minFileSizeBytes = 1L)
        )

        assertTrue(summary.duplicateGroups.isEmpty())
    }

    @Test
    fun `respects minFileSizeBytes and hidden files filter`() = runTest {
        val smallPayload = ByteArray(500) { 1 }
        val bigPayload = ByteArray(15_000) { 2 }

        val small1 = createTempScannedFile("s1.txt", smallPayload)
        val small2 = createTempScannedFile("s2.txt", smallPayload)
        val hidden1 = createTempScannedFile(".hidden1.dat", bigPayload)
        val hidden2 = createTempScannedFile(".hidden2.dat", bigPayload)

        val summary = detector.detect(
            files = listOf(small1, small2, hidden1, hidden2),
            config = ScanConfig(minFileSizeBytes = 10_000L, ignoreHiddenFiles = true)
        )

        assertEquals(0, summary.totalFilesScanned)
        assertTrue(summary.duplicateGroups.isEmpty())
    }
}

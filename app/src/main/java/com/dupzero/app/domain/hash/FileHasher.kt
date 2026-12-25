package com.dupzero.app.domain.hash

import com.dupzero.app.domain.model.ScannedFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest

interface ContentReader {
    fun openInputStream(file: ScannedFile): InputStream?
    fun readSampleWindow(file: ScannedFile, offset: Long, length: Int): ByteArray?
}

/**
 * Pure JVM ContentReader for direct file paths and unit tests.
 */
class JavaFileContentReader : ContentReader {
    override fun openInputStream(file: ScannedFile): InputStream? {
        val path = file.filePath ?: return null
        val target = File(path)
        return if (target.isFile && target.canRead()) target.inputStream() else null
    }

    override fun readSampleWindow(file: ScannedFile, offset: Long, length: Int): ByteArray? {
        val path = file.filePath ?: return null
        val target = File(path)
        if (!target.isFile || !target.canRead()) return null
        return runCatching {
            FileChannel.open(target.toPath(), StandardOpenOption.READ).use { channel ->
                val safeOffset = offset.coerceIn(0L, channel.size())
                val toRead = minOf(length.toLong(), channel.size() - safeOffset).toInt()
                if (toRead <= 0) return@use ByteArray(0)
                val buffer = ByteBuffer.allocate(toRead)
                channel.position(safeOffset)
                while (buffer.hasRemaining()) {
                    val read = channel.read(buffer)
                    if (read <= 0) break
                }
                buffer.array().copyOf(buffer.position())
            }
        }.getOrNull()
    }
}

class FileHasher(private val contentReader: ContentReader) {

    companion object {
        private const val SAMPLE_CHUNK_BYTES = 4096
        private const val FULL_HASH_THRESHOLD_BYTES = SAMPLE_CHUNK_BYTES * 4L // 16 KB
        private const val STREAM_BUFFER_BYTES = 64 * 1024
    }

    /**
     * Computes a fast partial fingerprint using head, middle, and tail windows.
     * Files up to 16 KB are hashed completely in a single pass.
     */
    suspend fun computePartialSignature(file: ScannedFile): String? {
        currentCoroutineContext().ensureActive()
        if (file.sizeBytes <= 0L) return null

        if (file.sizeBytes <= FULL_HASH_THRESHOLD_BYTES) {
            return computeFullSha256(file)
        }

        val digest = MessageDigest.getInstance("SHA-256")
        updateLong(digest, file.sizeBytes)

        val headOffset = 0L
        val midOffset = ((file.sizeBytes / 2L) - (SAMPLE_CHUNK_BYTES / 2L)).coerceAtLeast(0L)
        val tailOffset = (file.sizeBytes - SAMPLE_CHUNK_BYTES).coerceAtLeast(0L)

        val head = contentReader.readSampleWindow(file, headOffset, SAMPLE_CHUNK_BYTES)
        val mid = contentReader.readSampleWindow(file, midOffset, SAMPLE_CHUNK_BYTES)
        val tail = contentReader.readSampleWindow(file, tailOffset, SAMPLE_CHUNK_BYTES)

        if (head != null && mid != null && tail != null) {
            digest.update(head)
            digest.update(mid)
            digest.update(tail)
            return digest.digest().toHexString()
        }

        // Fallback for non-seekable streams (e.g., some SAF providers): sample head + stream skip
        return computePartialFromStream(file)
    }

    private suspend fun computePartialFromStream(file: ScannedFile): String? {
        val stream = contentReader.openInputStream(file) ?: return null
        return runCatching {
            stream.use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                updateLong(digest, file.sizeBytes)
                val buffer = ByteArray(SAMPLE_CHUNK_BYTES)
                val read = input.read(buffer)
                if (read > 0) {
                    digest.update(buffer, 0, read)
                }
                currentCoroutineContext().ensureActive()
                digest.digest().toHexString()
            }
        }.getOrNull()
    }

    /**
     * Computes exact SHA-256 over the full file content using a 64 KB buffer.
     */
    suspend fun computeFullSha256(file: ScannedFile): String? {
        val stream = contentReader.openInputStream(file) ?: return null
        return runCatching {
            stream.use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val bytesRead = input.read(buffer)
                    if (bytesRead <= 0) break
                    digest.update(buffer, 0, bytesRead)
                }
                digest.digest().toHexString()
            }
        }.getOrNull()
    }

    private fun updateLong(digest: MessageDigest, value: Long) {
        for (i in 7 downTo 0) {
            digest.update(((value ushr (i * 8)) and 0xFF).toByte())
        }
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }
}

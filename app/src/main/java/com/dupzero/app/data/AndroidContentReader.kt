package com.dupzero.app.data

import android.content.ContentResolver
import android.net.Uri
import com.dupzero.app.domain.hash.ContentReader
import com.dupzero.app.domain.model.ScannedFile
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

class AndroidContentReader(
    private val contentResolver: ContentResolver
) : ContentReader {

    override fun openInputStream(file: ScannedFile): InputStream? {
        val path = file.filePath
        if (!path.isNullOrBlank()) {
            val localFile = File(path)
            if (localFile.isFile && localFile.canRead()) {
                return runCatching { localFile.inputStream() }.getOrNull()
            }
        }
        return runCatching {
            contentResolver.openInputStream(Uri.parse(file.contentUri))
        }.getOrNull()
    }

    override fun readSampleWindow(file: ScannedFile, offset: Long, length: Int): ByteArray? {
        val path = file.filePath
        if (!path.isNullOrBlank()) {
            val localFile = File(path)
            if (localFile.isFile && localFile.canRead()) {
                val direct = readChannelWindow(localFile, offset, length)
                if (direct != null) return direct
            }
        }

        return runCatching {
            contentResolver.openFileDescriptor(Uri.parse(file.contentUri), "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { channel ->
                    val size = channel.size()
                    if (size <= 0L) return@use null
                    val safeOffset = offset.coerceIn(0L, size)
                    val toRead = minOf(length.toLong(), size - safeOffset).toInt()
                    if (toRead <= 0) return@use ByteArray(0)
                    val buffer = ByteBuffer.allocate(toRead)
                    channel.position(safeOffset)
                    while (buffer.hasRemaining()) {
                        val read = channel.read(buffer)
                        if (read <= 0) break
                    }
                    buffer.array().copyOf(buffer.position())
                }
            }
        }.getOrNull()
    }

    private fun readChannelWindow(file: File, offset: Long, length: Int): ByteArray? {
        return runCatching {
            FileChannel.open(file.toPath(), StandardOpenOption.READ).use { channel ->
                val size = channel.size()
                val safeOffset = offset.coerceIn(0L, size)
                val toRead = minOf(length.toLong(), size - safeOffset).toInt()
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

package com.dupzero.app.data

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.dupzero.app.domain.model.ScannedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DeleteOutcome(
    val deletedIds: Set<String>,
    val freedBytes: Long,
    val failedIds: Set<String>,
    val pendingConfirmationIntent: IntentSender? = null,
    val pendingConfirmationFiles: List<ScannedFile> = emptyList()
)

class FileDeleter(private val context: Context) {

    suspend fun deleteFiles(files: List<ScannedFile>): DeleteOutcome = withContext(Dispatchers.IO) {
        if (files.isEmpty()) {
            return@withContext DeleteOutcome(emptySet(), 0L, emptySet())
        }

        val deletedIds = LinkedHashSet<String>()
        val failedIds = LinkedHashSet<String>()
        var freedBytes = 0L

        val directTargets = ArrayList<ScannedFile>()
        val mediaStoreBatchTargets = ArrayList<ScannedFile>()

        val hasAllFiles = PermissionHelper.hasAllFilesAccess()

        for (file in files) {
            when {
                // SAF document tree file
                !file.isMediaStoreItem && file.contentUri.startsWith("content://") -> {
                    directTargets.add(file)
                }
                // Direct filesystem delete when All Files Access is granted or on legacy Android
                (hasAllFiles || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) &&
                    !file.filePath.isNullOrBlank() -> {
                    directTargets.add(file)
                }
                // Android 11+ MediaStore batch delete request
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    file.isMediaStoreItem &&
                    file.contentUri.startsWith("content://") -> {
                    mediaStoreBatchTargets.add(file)
                }
                else -> {
                    directTargets.add(file)
                }
            }
        }

        val pathsToRescan = ArrayList<String>()
        var recoverableIntent: IntentSender? = null
        val recoverableFiles = ArrayList<ScannedFile>()

        for (file in directTargets) {
            var success = false
            val path = file.filePath

            if (!path.isNullOrBlank() && (hasAllFiles || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)) {
                val target = File(path)
                if (!target.exists() || target.delete()) {
                    success = true
                    pathsToRescan.add(path)
                }
            }

            if (!success && !file.isMediaStoreItem && file.contentUri.startsWith("content://")) {
                success = runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(file.contentUri))
                }.getOrDefault(false)
            }

            if (!success && file.contentUri.startsWith("content://")) {
                try {
                    val rows = context.contentResolver.delete(Uri.parse(file.contentUri), null, null)
                    success = rows > 0
                } catch (securityEx: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        securityEx is RecoverableSecurityException &&
                        recoverableIntent == null
                    ) {
                        recoverableIntent = securityEx.userAction.actionIntent.intentSender
                        recoverableFiles.add(file)
                    }
                }
            }

            if (success) {
                deletedIds.add(file.id)
                freedBytes += file.sizeBytes
            } else if (file !in recoverableFiles) {
                failedIds.add(file.id)
            }
        }

        if (pathsToRescan.isNotEmpty()) {
            runCatching {
                MediaScannerConnection.scanFile(context, pathsToRescan.toTypedArray(), null, null)
            }
        }

        // If we have Android 11+ MediaStore items needing user confirmation via createDeleteRequest
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mediaStoreBatchTargets.isNotEmpty()) {
            val uris = mediaStoreBatchTargets.map { Uri.parse(it.contentUri) }
            val sender = runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
            }.getOrNull()

            if (sender != null) {
                return@withContext DeleteOutcome(
                    deletedIds = deletedIds,
                    freedBytes = freedBytes,
                    failedIds = failedIds,
                    pendingConfirmationIntent = sender,
                    pendingConfirmationFiles = mediaStoreBatchTargets
                )
            } else {
                mediaStoreBatchTargets.forEach { failedIds.add(it.id) }
            }
        }

        DeleteOutcome(
            deletedIds = deletedIds,
            freedBytes = freedBytes,
            failedIds = failedIds,
            pendingConfirmationIntent = recoverableIntent,
            pendingConfirmationFiles = recoverableFiles
        )
    }
}

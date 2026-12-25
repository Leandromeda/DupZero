package com.dupzero.app.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.dupzero.app.domain.model.FileCategory
import com.dupzero.app.domain.model.ScanConfig
import com.dupzero.app.domain.model.ScannedFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

class StorageScanner(private val context: Context) {

    suspend fun indexFiles(
        config: ScanConfig,
        onIndexedProgress: suspend (count: Int, currentName: String?) -> Unit = { _, _ -> }
    ): List<ScannedFile> {
        val treeUriStr = config.customTreeUri
        if (!treeUriStr.isNullOrBlank()) {
            return scanSafTree(Uri.parse(treeUriStr), config, onIndexedProgress)
        }

        if (PermissionHelper.hasAllFilesAccess()) {
            val allFiles = scanExternalFilesystem(config, onIndexedProgress)
            if (allFiles.isNotEmpty()) return allFiles
        }

        return scanMediaStore(config, onIndexedProgress)
    }

    private suspend fun scanSafTree(
        treeUri: Uri,
        config: ScanConfig,
        onIndexedProgress: suspend (Int, String?) -> Unit
    ): List<ScannedFile> {
        val resolver = context.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val stack = ArrayDeque<Pair<String, String>>()
        stack.addLast(rootDocId to (config.customFolderName ?: "Pasta selecionada"))

        val results = ArrayList<ScannedFile>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (parentDocId, parentPath) = stack.removeLast()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                    val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        currentCoroutineContext().ensureActive()
                        val docId = cursor.getString(idCol) ?: continue
                        val name = cursor.getString(nameCol) ?: continue
                        if (config.ignoreHiddenFiles && name.startsWith(".")) continue

                        val mime = cursor.getString(mimeCol).orEmpty()
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            stack.addLast(docId to "$parentPath/$name")
                            continue
                        }

                        val size = cursor.getLong(sizeCol)
                        if (size < config.minFileSizeBytes.coerceAtLeast(1L)) continue

                        val category = FileCategory.fromMimeAndName(mime, name)
                        if (category !in config.categories) continue

                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val modified = cursor.getLong(modCol)

                        results.add(
                            ScannedFile(
                                id = "saf:$docUri",
                                name = name,
                                displayPath = parentPath,
                                sizeBytes = size,
                                lastModifiedMs = modified,
                                mimeType = mime,
                                category = category,
                                contentUri = docUri.toString(),
                                filePath = null,
                                isMediaStoreItem = false
                            )
                        )

                        if (results.size % 50 == 0) {
                            onIndexedProgress(results.size, name)
                        }
                    }
                }
            }
        }

        onIndexedProgress(results.size, null)
        return results
    }

    private suspend fun scanExternalFilesystem(
        config: ScanConfig,
        onIndexedProgress: suspend (Int, String?) -> Unit
    ): List<ScannedFile> {
        val root = Environment.getExternalStorageDirectory() ?: return emptyList()
        if (!root.exists() || !root.canRead()) return emptyList()

        val rootPath = root.absolutePath.trimEnd('/')
        val results = ArrayList<ScannedFile>()
        val stack = ArrayDeque<File>()
        stack.addLast(root)

        val mediaLookup = buildMediaPathLookup()

        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue

            for (child in children) {
                currentCoroutineContext().ensureActive()
                val name = child.name
                if (config.ignoreHiddenFiles && name.startsWith(".")) continue

                if (child.isDirectory) {
                    val rel = child.absolutePath.removePrefix("$rootPath/")
                    if (rel.equals("Android/data", ignoreCase = true) ||
                        rel.equals("Android/obb", ignoreCase = true) ||
                        rel.startsWith("Android/data/", ignoreCase = true) ||
                        rel.startsWith("Android/obb/", ignoreCase = true)
                    ) {
                        continue
                    }
                    stack.addLast(child)
                } else if (child.isFile) {
                    val size = child.length()
                    if (size < config.minFileSizeBytes.coerceAtLeast(1L)) continue

                    val category = FileCategory.fromMimeAndName(null, name)
                    if (category !in config.categories) continue

                    val absPath = child.absolutePath
                    val parentRel = child.parentFile?.absolutePath
                        ?.removePrefix(rootPath)
                        ?.trimStart('/')
                        ?.ifBlank { "Armazenamento interno" }
                        ?: "Armazenamento interno"

                    val mediaUri = mediaLookup[absPath]
                    val contentUri = mediaUri ?: Uri.fromFile(child).toString()

                    results.add(
                        ScannedFile(
                            id = "file:$absPath",
                            name = name,
                            displayPath = parentRel,
                            sizeBytes = size,
                            lastModifiedMs = child.lastModified(),
                            mimeType = guessMime(category, name),
                            category = category,
                            contentUri = contentUri,
                            filePath = absPath,
                            isMediaStoreItem = mediaUri != null
                        )
                    )

                    if (results.size % 100 == 0) {
                        onIndexedProgress(results.size, name)
                    }
                }
            }
        }

        onIndexedProgress(results.size, null)
        return results
    }

    private suspend fun scanMediaStore(
        config: ScanConfig,
        onIndexedProgress: suspend (Int, String?) -> Unit
    ): List<ScannedFile> {
        val results = LinkedHashMap<String, ScannedFile>()

        val collections = buildList {
            if (FileCategory.IMAGES in config.categories) {
                add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI to FileCategory.IMAGES)
            }
            if (FileCategory.VIDEOS in config.categories) {
                add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI to FileCategory.VIDEOS)
            }
            if (FileCategory.AUDIO in config.categories) {
                add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to FileCategory.AUDIO)
            }
            if (FileCategory.DOCUMENTS in config.categories || FileCategory.OTHERS in config.categories) {
                add(MediaStore.Files.getContentUri("external") to null)
            }
        }

        for ((uri, forcedCategory) in collections) {
            currentCoroutineContext().ensureActive()
            queryMediaCollection(uri, forcedCategory, config, results, onIndexedProgress)
        }

        onIndexedProgress(results.size, null)
        return results.values.toList()
    }

    private suspend fun queryMediaCollection(
        collectionUri: Uri,
        forcedCategory: FileCategory?,
        config: ScanConfig,
        results: LinkedHashMap<String, ScannedFile>,
        onIndexedProgress: suspend (Int, String?) -> Unit
    ) {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            }
            if (forcedCategory == FileCategory.IMAGES || forcedCategory == FileCategory.VIDEOS) {
                add(MediaStore.MediaColumns.WIDTH)
                add(MediaStore.MediaColumns.HEIGHT)
            }
        }.toTypedArray()

        val selection = "${MediaStore.MediaColumns.SIZE} >= ?"
        val selectionArgs = arrayOf(config.minFileSizeBytes.coerceAtLeast(1L).toString())

        runCatching {
            context.contentResolver.query(
                collectionUri,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.SIZE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val modIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else -1
                val widthIdx = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightIdx = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)

                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val rowId = cursor.getLong(idIdx)
                    val name = cursor.getString(nameIdx) ?: continue
                    if (config.ignoreHiddenFiles && name.startsWith(".")) continue

                    val size = cursor.getLong(sizeIdx)
                    if (size < config.minFileSizeBytes.coerceAtLeast(1L)) continue

                    val mime = cursor.getString(mimeIdx).orEmpty()
                    val category = forcedCategory ?: FileCategory.fromMimeAndName(mime, name)
                    if (category !in config.categories) continue

                    val filePath = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                    if (config.ignoreHiddenFiles && filePath != null &&
                        filePath.split('/').any { it.startsWith(".") }
                    ) {
                        continue
                    }

                    val relPath = if (relIdx >= 0) {
                        cursor.getString(relIdx)?.trimEnd('/')
                    } else {
                        filePath?.substringBeforeLast('/', "")
                    }.orEmpty().ifBlank { "Armazenamento" }

                    val itemUri = ContentUris.withAppendedId(collectionUri, rowId)
                    val dedupKey = filePath?.let { "path:$it" } ?: "uri:$itemUri"
                    if (results.containsKey(dedupKey)) continue

                    val modSeconds = cursor.getLong(modIdx)
                    val width = if (widthIdx >= 0) cursor.getInt(widthIdx).takeIf { it > 0 } else null
                    val height = if (heightIdx >= 0) cursor.getInt(heightIdx).takeIf { it > 0 } else null

                    results[dedupKey] = ScannedFile(
                        id = dedupKey,
                        name = name,
                        displayPath = relPath,
                        sizeBytes = size,
                        lastModifiedMs = modSeconds * 1000L,
                        mimeType = mime,
                        category = category,
                        contentUri = itemUri.toString(),
                        filePath = filePath,
                        width = width,
                        height = height,
                        isMediaStoreItem = true
                    )

                    if (results.size % 100 == 0) {
                        onIndexedProgress(results.size, name)
                    }
                }
            }
        }
    }

    private fun buildMediaPathLookup(): Map<String, String> {
        val map = HashMap<String, String>(512)
        val uris = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        )
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA)
        for (collectionUri in uris) {
            runCatching {
                context.contentResolver.query(collectionUri, projection, null, null, null)?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val dataCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
                    while (c.moveToNext()) {
                        val path = c.getString(dataCol) ?: continue
                        val id = c.getLong(idCol)
                        map[path] = ContentUris.withAppendedId(collectionUri, id).toString()
                    }
                }
            }
        }
        return map
    }

    private fun guessMime(category: FileCategory, name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (category) {
            FileCategory.IMAGES -> "image/${if (ext == "jpg") "jpeg" else ext.ifBlank { "*" }}"
            FileCategory.VIDEOS -> "video/${ext.ifBlank { "*" }}"
            FileCategory.AUDIO -> "audio/${ext.ifBlank { "*" }}"
            FileCategory.DOCUMENTS -> if (ext == "pdf") "application/pdf" else "application/octet-stream"
            FileCategory.OTHERS -> "application/octet-stream"
        }
    }
}

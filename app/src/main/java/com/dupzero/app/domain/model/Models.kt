package com.dupzero.app.domain.model

enum class FileCategory(val labelPt: String) {
    IMAGES("Imagens"),
    VIDEOS("Vídeos"),
    AUDIO("Áudios"),
    DOCUMENTS("Documentos"),
    OTHERS("Outros");

    companion object {
        private val documentExtensions = setOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "csv", "rtf", "odt", "ods", "odp", "md", "epub", "zip", "rar", "7z", "apk"
        )

        fun fromMimeAndName(mimeType: String?, fileName: String): FileCategory {
            val mime = mimeType?.lowercase().orEmpty()
            return when {
                mime.startsWith("image/") -> IMAGES
                mime.startsWith("video/") -> VIDEOS
                mime.startsWith("audio/") -> AUDIO
                mime.startsWith("text/") || mime == "application/pdf" ||
                    mime.contains("document") || mime.contains("spreadsheet") ||
                    mime.contains("presentation") -> DOCUMENTS
                else -> {
                    val ext = fileName.substringAfterLast('.', "").lowercase()
                    when {
                        ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "dng") -> IMAGES
                        ext in setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v") -> VIDEOS
                        ext in setOf("mp3", "wav", "ogg", "m4a", "flac", "aac", "opus") -> AUDIO
                        ext in documentExtensions -> DOCUMENTS
                        else -> OTHERS
                    }
                }
            }
        }
    }
}

data class ScannedFile(
    val id: String,
    val name: String,
    val displayPath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val mimeType: String,
    val category: FileCategory,
    val contentUri: String,
    val filePath: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val isMediaStoreItem: Boolean = true
)

data class DuplicateGroup(
    val id: String,
    val sha256: String,
    val fileSizeBytes: Long,
    val category: FileCategory,
    val files: List<ScannedFile>
) {
    val copyCount: Int get() = files.size
    val wastedBytes: Long get() = fileSizeBytes * (files.size - 1).coerceAtLeast(0)
}

enum class KeepStrategy(val titlePt: String, val descriptionPt: String) {
    KEEP_OLDEST(
        titlePt = "Manter mais antigo",
        descriptionPt = "Preserva o arquivo original mais antigo e marca as cópias recentes"
    ),
    KEEP_NEWEST(
        titlePt = "Manter mais recente",
        descriptionPt = "Preserva a cópia modificada por último e marca as antigas"
    ),
    KEEP_SHORTEST_PATH(
        titlePt = "Manter pasta principal",
        descriptionPt = "Prioriza pastas como DCIM/Pictures/Documents antes de Downloads/WhatsApp"
    )
}

enum class SortOrder(val labelPt: String) {
    MOST_SPACE_SAVED("Maior economia"),
    MOST_COPIES("Mais cópias"),
    LARGEST_FILE("Maior arquivo"),
    NAME_ASC("Nome (A-Z)")
}

enum class ScanStage(val labelPt: String) {
    IDLE("Pronto para analisar"),
    INDEXING("Listando arquivos do aparelho…"),
    GROUPING_BY_SIZE("Comparando tamanhos…"),
    PARTIAL_HASHING("Verificação rápida de assinaturas…"),
    FULL_HASHING("Verificação exata SHA-256…"),
    COMPLETED("Análise concluída"),
    CANCELLED("Análise cancelada"),
    ERROR("Erro na análise")
}

data class ScanProgress(
    val stage: ScanStage = ScanStage.IDLE,
    val totalIndexed: Int = 0,
    val candidateFiles: Int = 0,
    val processedFiles: Int = 0,
    val groupsFoundSoFar: Int = 0,
    val recoverableBytesSoFar: Long = 0L,
    val currentFileName: String? = null
) {
    val fraction: Float
        get() = when (stage) {
            ScanStage.COMPLETED -> 1f
            ScanStage.PARTIAL_HASHING, ScanStage.FULL_HASHING -> {
                if (candidateFiles > 0) (processedFiles.toFloat() / candidateFiles).coerceIn(0f, 1f)
                else 0f
            }
            else -> 0f
        }
}

data class ScanConfig(
    val categories: Set<FileCategory> = FileCategory.entries.toSet(),
    val minFileSizeBytes: Long = 10_240L, // 10 KB default to skip tiny thumbnails/system stubs
    val ignoreHiddenFiles: Boolean = true,
    val customTreeUri: String? = null,
    val customFolderName: String? = null
)

data class ScanSummary(
    val totalFilesScanned: Int = 0,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val durationMs: Long = 0L
) {
    val totalDuplicateFiles: Int get() = duplicateGroups.sumOf { (it.files.size - 1).coerceAtLeast(0) }
    val totalRecoverableBytes: Long get() = duplicateGroups.sumOf { it.wastedBytes }
}

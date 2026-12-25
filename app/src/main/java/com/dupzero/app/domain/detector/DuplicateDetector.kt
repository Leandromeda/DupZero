package com.dupzero.app.domain.detector

import com.dupzero.app.domain.hash.FileHasher
import com.dupzero.app.domain.model.DuplicateGroup
import com.dupzero.app.domain.model.FileCategory
import com.dupzero.app.domain.model.ScanConfig
import com.dupzero.app.domain.model.ScanProgress
import com.dupzero.app.domain.model.ScanStage
import com.dupzero.app.domain.model.ScanSummary
import com.dupzero.app.domain.model.ScannedFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class DuplicateDetector(
    private val fileHasher: FileHasher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val parallelism: Int = 4
) {

    suspend fun detect(
        files: List<ScannedFile>,
        config: ScanConfig = ScanConfig(),
        onProgress: suspend (ScanProgress) -> Unit = {}
    ): ScanSummary = withContext(ioDispatcher) {
        val startMs = System.currentTimeMillis()

        val eligibleFiles = files.filter { file ->
            file.sizeBytes >= config.minFileSizeBytes.coerceAtLeast(1L) &&
                file.category in config.categories &&
                (!config.ignoreHiddenFiles || !file.name.startsWith("."))
        }

        onProgress(
            ScanProgress(
                stage = ScanStage.GROUPING_BY_SIZE,
                totalIndexed = eligibleFiles.size
            )
        )

        // Stage 1: Group strictly by exact byte size
        val sizeBuckets = eligibleFiles
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size > 1 }

        val sizeCandidates = sizeBuckets.flatten()
        if (sizeCandidates.isEmpty()) {
            val summary = ScanSummary(
                totalFilesScanned = eligibleFiles.size,
                duplicateGroups = emptyList(),
                durationMs = System.currentTimeMillis() - startMs
            )
            onProgress(
                ScanProgress(
                    stage = ScanStage.COMPLETED,
                    totalIndexed = eligibleFiles.size
                )
            )
            return@withContext summary
        }

        // Stage 2: Fast partial fingerprint on head/middle/tail windows
        val partialProcessed = AtomicInteger(0)
        val semaphore = Semaphore(parallelism.coerceAtLeast(1))

        onProgress(
            ScanProgress(
                stage = ScanStage.PARTIAL_HASHING,
                totalIndexed = eligibleFiles.size,
                candidateFiles = sizeCandidates.size,
                processedFiles = 0
            )
        )

        val partialResults = coroutineScope {
            sizeCandidates.map { file ->
                async {
                    semaphore.withPermit {
                        val partial = fileHasher.computePartialSignature(file)
                        val done = partialProcessed.incrementAndGet()
                        if (done % 10 == 0 || done == sizeCandidates.size) {
                            onProgress(
                                ScanProgress(
                                    stage = ScanStage.PARTIAL_HASHING,
                                    totalIndexed = eligibleFiles.size,
                                    candidateFiles = sizeCandidates.size,
                                    processedFiles = done,
                                    currentFileName = file.name
                                )
                            )
                        }
                        if (partial != null) (file.sizeBytes to partial) to file else null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        val partialCollisions = partialResults
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })
            .values
            .filter { it.size > 1 }
            .flatten()

        if (partialCollisions.isEmpty()) {
            val summary = ScanSummary(
                totalFilesScanned = eligibleFiles.size,
                duplicateGroups = emptyList(),
                durationMs = System.currentTimeMillis() - startMs
            )
            onProgress(
                ScanProgress(
                    stage = ScanStage.COMPLETED,
                    totalIndexed = eligibleFiles.size
                )
            )
            return@withContext summary
        }

        // Stage 3: Full SHA-256 verification on colliding candidates
        val fullProcessed = AtomicInteger(0)
        onProgress(
            ScanProgress(
                stage = ScanStage.FULL_HASHING,
                totalIndexed = eligibleFiles.size,
                candidateFiles = partialCollisions.size,
                processedFiles = 0
            )
        )

        val fullResults = coroutineScope {
            partialCollisions.map { file ->
                async {
                    semaphore.withPermit {
                        val sha256 = fileHasher.computeFullSha256(file)
                        val done = fullProcessed.incrementAndGet()
                        if (done % 5 == 0 || done == partialCollisions.size) {
                            onProgress(
                                ScanProgress(
                                    stage = ScanStage.FULL_HASHING,
                                    totalIndexed = eligibleFiles.size,
                                    candidateFiles = partialCollisions.size,
                                    processedFiles = done,
                                    currentFileName = file.name
                                )
                            )
                        }
                        if (sha256 != null) (file.sizeBytes to sha256) to file else null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        val duplicateGroups = fullResults
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })
            .entries
            .filter { it.value.size > 1 }
            .map { (key, groupFiles) ->
                val (sizeBytes, sha256) = key
                val distinctFiles = groupFiles.distinctBy { it.id }
                DuplicateGroup(
                    id = "${sizeBytes}_${sha256}",
                    sha256 = sha256,
                    fileSizeBytes = sizeBytes,
                    category = dominantCategory(distinctFiles),
                    files = distinctFiles.sortedBy { it.lastModifiedMs }
                )
            }
            .filter { it.files.size > 1 }
            .sortedByDescending { it.wastedBytes }

        val summary = ScanSummary(
            totalFilesScanned = eligibleFiles.size,
            duplicateGroups = duplicateGroups,
            durationMs = System.currentTimeMillis() - startMs
        )

        onProgress(
            ScanProgress(
                stage = ScanStage.COMPLETED,
                totalIndexed = eligibleFiles.size,
                candidateFiles = partialCollisions.size,
                processedFiles = partialCollisions.size,
                groupsFoundSoFar = duplicateGroups.size,
                recoverableBytesSoFar = summary.totalRecoverableBytes
            )
        )

        summary
    }

    private fun dominantCategory(files: List<ScannedFile>): FileCategory {
        return files.groupingBy { it.category }.eachCount().maxByOrNull { it.value }?.key
            ?: FileCategory.OTHERS
    }
}

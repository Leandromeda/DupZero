package com.dupzero.app.domain.selection

import com.dupzero.app.domain.model.DuplicateGroup
import com.dupzero.app.domain.model.KeepStrategy
import com.dupzero.app.domain.model.ScannedFile

object SmartSelector {

    /**
     * Picks the single file to keep ("original") in a duplicate group based on [strategy].
     */
    fun pickKeeper(group: DuplicateGroup, strategy: KeepStrategy): ScannedFile {
        val files = group.files
        if (files.size <= 1) return files.first()

        return when (strategy) {
            KeepStrategy.KEEP_OLDEST -> files.minWith(
                compareBy<ScannedFile> { it.lastModifiedMs }
                    .thenByDescending { pathPriority(it.displayPath) }
                    .thenBy { it.displayPath.length }
            )

            KeepStrategy.KEEP_NEWEST -> files.maxWith(
                compareBy<ScannedFile> { it.lastModifiedMs }
                    .thenBy { pathPriority(it.displayPath) }
                    .thenByDescending { -it.displayPath.length }
            )

            KeepStrategy.KEEP_SHORTEST_PATH -> files.maxWith(
                compareBy<ScannedFile> { pathPriority(it.displayPath) }
                    .thenBy { -it.displayPath.length }
                    .thenBy { -it.lastModifiedMs }
            )
        }
    }

    /**
     * Returns all file IDs across [groups] that should be marked for deletion,
     * guaranteeing at least one copy (the keeper) remains unselected in every group.
     */
    fun selectDuplicates(
        groups: List<DuplicateGroup>,
        strategy: KeepStrategy
    ): Set<String> {
        val toDelete = LinkedHashSet<String>()
        for (group in groups) {
            if (group.files.size <= 1) continue
            val keeper = pickKeeper(group, strategy)
            for (file in group.files) {
                if (file.id != keeper.id) {
                    toDelete.add(file.id)
                }
            }
        }
        return toDelete
    }

    /**
     * Higher score = more likely to be the canonical/original folder rather than a messaging or download copy.
     */
    internal fun pathPriority(displayPath: String): Int {
        val lower = displayPath.lowercase()
        return when {
            lower.contains("dcim/camera") -> 100
            lower.contains("dcim/") -> 90
            lower.contains("pictures/") && !lower.contains("whatsapp") && !lower.contains("telegram") -> 80
            lower.contains("movies/") && !lower.contains("whatsapp") -> 75
            lower.contains("music/") -> 75
            lower.contains("documents/") -> 70
            lower.contains("download") -> 40
            lower.contains("whatsapp") || lower.contains("telegram") -> 20
            lower.contains("cache") || lower.contains("temp") -> 5
            else -> 50
        }
    }
}

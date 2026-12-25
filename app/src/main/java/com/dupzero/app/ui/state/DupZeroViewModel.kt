package com.dupzero.app.ui.state

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dupzero.app.data.AndroidContentReader
import com.dupzero.app.data.FileDeleter
import com.dupzero.app.data.PermissionHelper
import com.dupzero.app.data.PermissionStatus
import com.dupzero.app.data.StorageScanner
import com.dupzero.app.domain.detector.DuplicateDetector
import com.dupzero.app.domain.hash.FileHasher
import com.dupzero.app.domain.model.DuplicateGroup
import com.dupzero.app.domain.model.FileCategory
import com.dupzero.app.domain.model.KeepStrategy
import com.dupzero.app.domain.model.ScanConfig
import com.dupzero.app.domain.model.ScanProgress
import com.dupzero.app.domain.model.ScanStage
import com.dupzero.app.domain.model.ScanSummary
import com.dupzero.app.domain.model.ScannedFile
import com.dupzero.app.domain.model.SortOrder
import com.dupzero.app.domain.selection.SmartSelector
import com.dupzero.app.domain.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DupZeroUiState(
    val permissionStatus: PermissionStatus = PermissionStatus(
        hasAnyMediaOrStorageAccess = false,
        hasFullMediaAccess = false,
        isPartialMediaAccess = false,
        hasAllFilesAccess = false
    ),
    val scanConfig: ScanConfig = ScanConfig(),
    val scanProgress: ScanProgress = ScanProgress(),
    val isScanning: Boolean = false,
    val summary: ScanSummary? = null,
    val selectedCategoryFilter: FileCategory? = null,
    val sortOrder: SortOrder = SortOrder.MOST_SPACE_SAVED,
    val searchQuery: String = "",
    val keepStrategy: KeepStrategy = KeepStrategy.KEEP_OLDEST,
    val selectedForDeletionIds: Set<String> = emptySet(),
    val keeperIdsByGroup: Map<String, String> = emptyMap(),
    val collapsedGroupIds: Set<String> = emptySet(),
    val previewFile: ScannedFile? = null,
    val singleFilePendingDelete: ScannedFile? = null,
    val isDeleting: Boolean = false,
    val pendingDeleteIntent: IntentSender? = null,
    val pendingDeleteFiles: List<ScannedFile> = emptyList(),
    val showConfirmDeleteDialog: Boolean = false,
    val showAllFilesPromptDialog: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val totalFreedSessionBytes: Long = 0L,
    val snackbarMessage: String? = null
) {
    val visibleGroups: List<DuplicateGroup>
        get() {
            val groups = summary?.duplicateGroups.orEmpty()
            val query = searchQuery.trim().lowercase()

            val filtered = groups.filter { group ->
                val matchesCat = selectedCategoryFilter == null || group.category == selectedCategoryFilter
                val matchesQuery = query.isEmpty() || group.files.any { file ->
                    file.name.lowercase().contains(query) ||
                        file.displayPath.lowercase().contains(query)
                }
                matchesCat && matchesQuery
            }

            return when (sortOrder) {
                SortOrder.MOST_SPACE_SAVED -> filtered.sortedByDescending { it.wastedBytes }
                SortOrder.MOST_COPIES -> filtered.sortedByDescending { it.copyCount }
                SortOrder.LARGEST_FILE -> filtered.sortedByDescending { it.fileSizeBytes }
                SortOrder.NAME_ASC -> filtered.sortedBy { it.files.firstOrNull()?.name?.lowercase().orEmpty() }
            }
        }

    val selectedFiles: List<ScannedFile>
        get() {
            val ids = selectedForDeletionIds
            if (ids.isEmpty()) return emptyList()
            return summary?.duplicateGroups
                .orEmpty()
                .flatMap { it.files }
                .filter { it.id in ids }
        }

    val selectedCount: Int get() = selectedFiles.size
    val selectedBytes: Long get() = selectedFiles.sumOf { it.sizeBytes }

    val groupsWithAllCopiesSelected: Int
        get() = summary?.duplicateGroups.orEmpty().count { group ->
            group.files.isNotEmpty() && group.files.all { it.id in selectedForDeletionIds }
        }
}

class DupZeroViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val scanner = StorageScanner(appContext)
    private val detector = DuplicateDetector(FileHasher(AndroidContentReader(appContext.contentResolver)))
    private val deleter = FileDeleter(appContext)

    private val _uiState = MutableStateFlow(
        DupZeroUiState(permissionStatus = PermissionHelper.checkStatus(appContext))
    )
    val uiState: StateFlow<DupZeroUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var hasPromptedRuntimeOnStartup = false
    private var hasPromptedAllFilesOnStartup = false

    fun shouldRequestStartupRuntimePermissions(): Boolean {
        if (hasPromptedRuntimeOnStartup) return false
        hasPromptedRuntimeOnStartup = true
        val status = PermissionHelper.checkStatus(appContext)
        _uiState.update { it.copy(permissionStatus = status) }
        return !status.hasFullMediaAccess
    }

    fun onStartupRuntimePermissionsHandled() {
        val status = PermissionHelper.checkStatus(appContext)
        val shouldShowAllFiles = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
            !status.hasAllFilesAccess &&
            !hasPromptedAllFilesOnStartup
        if (shouldShowAllFiles) {
            hasPromptedAllFilesOnStartup = true
        }
        _uiState.update {
            it.copy(
                permissionStatus = status,
                showAllFilesPromptDialog = shouldShowAllFiles
            )
        }
    }

    fun dismissAllFilesPrompt() {
        _uiState.update { it.copy(showAllFilesPromptDialog = false) }
    }

    fun refreshPermissions() {
        val status = PermissionHelper.checkStatus(appContext)
        _uiState.update {
            it.copy(
                permissionStatus = status,
                showAllFilesPromptDialog = if (status.hasAllFilesAccess) false else it.showAllFilesPromptDialog
            )
        }
    }

    fun startScan() {
        if (_uiState.value.isScanning) return
        val status = PermissionHelper.checkStatus(appContext)
        _uiState.update { it.copy(permissionStatus = status) }

        val config = _uiState.value.scanConfig
        if (!status.hasAnyMediaOrStorageAccess && config.customTreeUri == null) {
            _uiState.update {
                it.copy(snackbarMessage = "Conceda permissão de armazenamento ou escolha uma pasta.")
            }
            return
        }

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanProgress = ScanProgress(stage = ScanStage.INDEXING),
                    snackbarMessage = null
                )
            }

            try {
                val indexedFiles = withContext(Dispatchers.IO) {
                    scanner.indexFiles(config) { count, name ->
                        _uiState.update { state ->
                            state.copy(
                                scanProgress = state.scanProgress.copy(
                                    stage = ScanStage.INDEXING,
                                    totalIndexed = count,
                                    currentFileName = name
                                )
                            )
                        }
                    }
                }

                val summary = detector.detect(indexedFiles, config) { progress ->
                    _uiState.update { it.copy(scanProgress = progress) }
                }

                val strategy = _uiState.value.keepStrategy
                val keepers = summary.duplicateGroups.associate { group ->
                    group.id to SmartSelector.pickKeeper(group, strategy).id
                }
                val autoSelected = SmartSelector.selectDuplicates(summary.duplicateGroups, strategy)

                _uiState.update {
                    it.copy(
                        isScanning = false,
                        summary = summary,
                        keeperIdsByGroup = keepers,
                        selectedForDeletionIds = autoSelected,
                        collapsedGroupIds = emptySet(),
                        selectedCategoryFilter = null
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = it.scanProgress.copy(stage = ScanStage.CANCELLED)
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = it.scanProgress.copy(stage = ScanStage.ERROR),
                        snackbarMessage = "Falha ao analisar arquivos: ${ex.localizedMessage ?: "erro desconhecido"}"
                    )
                }
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
    }

    fun toggleFileSelection(fileId: String) {
        _uiState.update { state ->
            val updated = state.selectedForDeletionIds.toMutableSet()
            if (!updated.add(fileId)) {
                updated.remove(fileId)
            }
            state.copy(selectedForDeletionIds = updated)
        }
    }

    fun applyKeepStrategy(strategy: KeepStrategy) {
        val groups = _uiState.value.summary?.duplicateGroups.orEmpty()
        val keepers = groups.associate { group ->
            group.id to SmartSelector.pickKeeper(group, strategy).id
        }
        val selected = SmartSelector.selectDuplicates(groups, strategy)
        _uiState.update {
            it.copy(
                keepStrategy = strategy,
                keeperIdsByGroup = keepers,
                selectedForDeletionIds = selected
            )
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedForDeletionIds = emptySet()) }
    }

    fun toggleGroupCollapsed(groupId: String) {
        _uiState.update { state ->
            val next = state.collapsedGroupIds.toMutableSet()
            if (!next.add(groupId)) next.remove(groupId)
            state.copy(collapsedGroupIds = next)
        }
    }

    fun setCategoryFilter(category: FileCategory?) {
        _uiState.update { it.copy(selectedCategoryFilter = category) }
    }

    fun setSortOrder(order: SortOrder) {
        _uiState.update { it.copy(sortOrder = order) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openPreview(file: ScannedFile) {
        _uiState.update { it.copy(previewFile = file) }
    }

    fun closePreview() {
        _uiState.update { it.copy(previewFile = null) }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettingsSheet = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun toggleConfigCategory(category: FileCategory) {
        _uiState.update { state ->
            val current = state.scanConfig.categories.toMutableSet()
            if (category in current) {
                if (current.size > 1) current.remove(category)
            } else {
                current.add(category)
            }
            state.copy(scanConfig = state.scanConfig.copy(categories = current))
        }
    }

    fun setMinFileSize(bytes: Long) {
        _uiState.update {
            it.copy(scanConfig = it.scanConfig.copy(minFileSizeBytes = bytes))
        }
    }

    fun setIgnoreHiddenFiles(ignore: Boolean) {
        _uiState.update {
            it.copy(scanConfig = it.scanConfig.copy(ignoreHiddenFiles = ignore))
        }
    }

    fun setCustomFolder(treeUri: Uri?, folderName: String?) {
        _uiState.update {
            it.copy(
                scanConfig = it.scanConfig.copy(
                    customTreeUri = treeUri?.toString(),
                    customFolderName = folderName
                )
            )
        }
    }

    fun requestSingleDelete(file: ScannedFile) {
        _uiState.update { it.copy(singleFilePendingDelete = file) }
    }

    fun dismissSingleDelete() {
        _uiState.update { it.copy(singleFilePendingDelete = null) }
    }

    fun confirmSingleDelete() {
        val target = _uiState.value.singleFilePendingDelete ?: return
        _uiState.update {
            it.copy(
                singleFilePendingDelete = null,
                previewFile = if (it.previewFile?.id == target.id) null else it.previewFile,
                isDeleting = true
            )
        }
        performDelete(listOf(target))
    }

    fun requestDeleteConfirmation() {
        if (_uiState.value.selectedCount > 0) {
            _uiState.update { it.copy(showConfirmDeleteDialog = true) }
        }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update { it.copy(showConfirmDeleteDialog = false) }
    }

    fun executeDeleteSelected() {
        val targets = _uiState.value.selectedFiles
        if (targets.isEmpty()) return

        _uiState.update {
            it.copy(
                showConfirmDeleteDialog = false,
                isDeleting = true
            )
        }
        performDelete(targets)
    }

    private fun performDelete(targets: List<ScannedFile>) {
        viewModelScope.launch {
            val outcome = deleter.deleteFiles(targets)

            if (outcome.deletedIds.isNotEmpty()) {
                applyDeletedFiles(outcome.deletedIds, outcome.freedBytes)
            }

            if (outcome.pendingConfirmationIntent != null && outcome.pendingConfirmationFiles.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        isDeleting = false,
                        pendingDeleteIntent = outcome.pendingConfirmationIntent,
                        pendingDeleteFiles = outcome.pendingConfirmationFiles
                    )
                }
            } else {
                val msg = buildDeleteFeedbackMessage(
                    deletedCount = outcome.deletedIds.size,
                    freedBytes = outcome.freedBytes,
                    failedCount = outcome.failedIds.size
                )
                _uiState.update {
                    it.copy(
                        isDeleting = false,
                        snackbarMessage = msg
                    )
                }
            }
        }
    }

    fun onPendingDeleteIntentLaunched() {
        _uiState.update { it.copy(pendingDeleteIntent = null) }
    }

    fun onSystemDeleteConfirmationResult(confirmed: Boolean) {
        val pending = _uiState.value.pendingDeleteFiles
        _uiState.update {
            it.copy(
                pendingDeleteIntent = null,
                pendingDeleteFiles = emptyList()
            )
        }
        if (confirmed && pending.isNotEmpty()) {
            val ids = pending.map { it.id }.toSet()
            val bytes = pending.sumOf { it.sizeBytes }
            applyDeletedFiles(ids, bytes)
            _uiState.update {
                it.copy(
                    snackbarMessage = buildDeleteFeedbackMessage(
                        deletedCount = ids.size,
                        freedBytes = bytes,
                        failedCount = 0
                    )
                )
            }
        } else {
            _uiState.update {
                it.copy(snackbarMessage = "Exclusão cancelada pelo usuário.")
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun applyDeletedFiles(deletedIds: Set<String>, freedBytes: Long) {
        _uiState.update { state ->
            val currentSummary = state.summary ?: return@update state
            val remainingGroups = currentSummary.duplicateGroups.mapNotNull { group ->
                val remainingFiles = group.files.filterNot { it.id in deletedIds }
                if (remainingFiles.size > 1) {
                    group.copy(files = remainingFiles)
                } else {
                    null
                }
            }
            val strategy = state.keepStrategy
            val updatedKeepers = remainingGroups.associate { group ->
                group.id to SmartSelector.pickKeeper(group, strategy).id
            }
            val updatedSelection = state.selectedForDeletionIds - deletedIds

            state.copy(
                summary = currentSummary.copy(duplicateGroups = remainingGroups),
                keeperIdsByGroup = updatedKeepers,
                selectedForDeletionIds = updatedSelection,
                totalFreedSessionBytes = state.totalFreedSessionBytes + freedBytes
            )
        }
    }

    private fun buildDeleteFeedbackMessage(
        deletedCount: Int,
        freedBytes: Long,
        failedCount: Int
    ): String {
        return when {
            deletedCount > 0 && failedCount == 0 ->
                "$deletedCount arquivo(s) removido(s) • ${Formatters.formatBytes(freedBytes)} liberados!"
            deletedCount > 0 && failedCount > 0 ->
                "$deletedCount removido(s) (${Formatters.formatBytes(freedBytes)}). $failedCount não pôde(ram) ser apagado(s)."
            failedCount > 0 ->
                "Não foi possível apagar os arquivos selecionados."
            else -> "Nenhum arquivo alterado."
        }
    }
}

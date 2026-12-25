package com.dupzero.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dupzero.app.domain.model.FileCategory
import com.dupzero.app.domain.model.KeepStrategy
import com.dupzero.app.domain.model.ScanStage
import com.dupzero.app.domain.model.ScannedFile
import com.dupzero.app.domain.model.SortOrder
import com.dupzero.app.domain.util.Formatters
import com.dupzero.app.ui.components.AllFilesAccessStartupDialog
import com.dupzero.app.ui.components.AppMetadata
import com.dupzero.app.ui.components.ConfirmDeleteDialog
import com.dupzero.app.ui.components.ConfirmSingleDeleteDialog
import com.dupzero.app.ui.components.DuplicateGroupCard
import com.dupzero.app.ui.components.FilePreviewSheet
import com.dupzero.app.ui.components.ScanSettingsSheet
import com.dupzero.app.ui.state.DupZeroUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DupZeroScreen(
    uiState: DupZeroUiState,
    onRequestPermissions: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onDismissAllFilesPrompt: () -> Unit,
    onPickCustomFolder: () -> Unit,
    onClearCustomFolder: () -> Unit,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onToggleFile: (String) -> Unit,
    onApplyKeepStrategy: (KeepStrategy) -> Unit,
    onClearSelection: () -> Unit,
    onToggleGroupCollapse: (String) -> Unit,
    onSetCategoryFilter: (FileCategory?) -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onSetSearchQuery: (String) -> Unit,
    onPreviewFile: (ScannedFile) -> Unit,
    onDismissPreview: () -> Unit,
    onRequestSingleDelete: (ScannedFile) -> Unit,
    onConfirmSingleDelete: () -> Unit,
    onDismissSingleDelete: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSettings: () -> Unit,
    onToggleConfigCategory: (FileCategory) -> Unit,
    onSetMinFileSize: (Long) -> Unit,
    onSetIgnoreHidden: (Boolean) -> Unit,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onSnackbarShown: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onSnackbarShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "DupZero",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (uiState.totalFreedSessionBytes > 0L) {
                                Text(
                                    text = "${Formatters.formatBytes(uiState.totalFreedSessionBytes)} liberados hoje",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onPickCustomFolder) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = "Escolher pasta"
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Configurações"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = uiState.selectedCount > 0 && !uiState.isScanning,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                BottomDeleteBar(
                    selectedCount = uiState.selectedCount,
                    selectedBytes = uiState.selectedBytes,
                    isDeleting = uiState.isDeleting,
                    onClear = onClearSelection,
                    onDelete = onRequestDelete
                )
            }
        }
    ) { innerPadding ->
        val summary = uiState.summary
        val visibleGroups = uiState.visibleGroups

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (uiState.selectedCount > 0) 96.dp else 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!uiState.permissionStatus.hasAnyMediaOrStorageAccess &&
                uiState.scanConfig.customTreeUri == null
            ) {
                item(key = "permission_banner") {
                    PermissionRequiredCard(
                        onGrantMedia = onRequestPermissions,
                        onPickFolder = onPickCustomFolder
                    )
                }
            } else if (uiState.permissionStatus.isPartialMediaAccess) {
                item(key = "partial_permission") {
                    PartialAccessBanner(
                        onExpandAccess = onRequestPermissions,
                        onRequestAllFiles = onRequestAllFilesAccess
                    )
                }
            }

            item(key = "hero_card") {
                HeroDashboardCard(
                    uiState = uiState,
                    onStartScan = onStartScan,
                    onCancelScan = onCancelScan,
                    onOpenSettings = onOpenSettings
                )
            }

            if (summary != null && summary.duplicateGroups.isNotEmpty() && !uiState.isScanning) {
                item(key = "strategy_bar") {
                    SmartStrategySelectorBar(
                        current = uiState.keepStrategy,
                        onSelect = onApplyKeepStrategy
                    )
                }

                item(key = "filters_bar") {
                    SearchAndFilterBar(
                        uiState = uiState,
                        onSearchChange = onSetSearchQuery,
                        onSelectCategory = onSetCategoryFilter,
                        onSelectSort = onSetSortOrder
                    )
                }

                if (visibleGroups.isEmpty()) {
                    item(key = "empty_filter") {
                        EmptyFilterState(onReset = {
                            onSetCategoryFilter(null)
                            onSetSearchQuery("")
                        })
                    }
                } else {
                    items(
                        items = visibleGroups,
                        key = { it.id }
                    ) { group ->
                        DuplicateGroupCard(
                            group = group,
                            keeperId = uiState.keeperIdsByGroup[group.id],
                            selectedIds = uiState.selectedForDeletionIds,
                            isExpanded = group.id !in uiState.collapsedGroupIds,
                            onToggleExpand = { onToggleGroupCollapse(group.id) },
                            onToggleFile = onToggleFile,
                            onPreviewFile = onPreviewFile,
                            onDeleteSingleFile = onRequestSingleDelete
                        )
                    }
                }
            } else if (summary != null && summary.duplicateGroups.isEmpty() && !uiState.isScanning) {
                item(key = "clean_state") {
                    CleanDeviceCelebrationCard(
                        totalScanned = summary.totalFilesScanned,
                        durationMs = summary.durationMs,
                        onRescan = onStartScan
                    )
                }
            }

            item(key = "developer_footer") {
                DeveloperAttributionFooter()
            }
        }
    }

    if (uiState.showAllFilesPromptDialog) {
        AllFilesAccessStartupDialog(
            onActivateAllFiles = {
                onDismissAllFilesPrompt()
                onRequestAllFilesAccess()
            },
            onDismiss = onDismissAllFilesPrompt
        )
    }

    if (uiState.showConfirmDeleteDialog) {
        ConfirmDeleteDialog(
            selectedCount = uiState.selectedCount,
            selectedBytes = uiState.selectedBytes,
            groupsWithAllSelected = uiState.groupsWithAllCopiesSelected,
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDeleteDialog
        )
    }

    uiState.singleFilePendingDelete?.let { target ->
        val group = uiState.summary?.duplicateGroups?.firstOrNull { g ->
            g.files.any { it.id == target.id }
        }
        val remaining = ((group?.files?.size ?: 1) - 1).coerceAtLeast(0)
        ConfirmSingleDeleteDialog(
            file = target,
            remainingCopiesInGroup = remaining,
            onConfirm = onConfirmSingleDelete,
            onDismiss = onDismissSingleDelete
        )
    }

    uiState.previewFile?.let { file ->
        val isKeeper = uiState.keeperIdsByGroup.values.contains(file.id)
        FilePreviewSheet(
            file = file,
            isSelectedForDeletion = file.id in uiState.selectedForDeletionIds,
            isKeeper = isKeeper,
            onToggleSelection = { onToggleFile(file.id) },
            onDeleteNow = { onRequestSingleDelete(file) },
            onDismiss = onDismissPreview
        )
    }

    if (uiState.showSettingsSheet) {
        ScanSettingsSheet(
            config = uiState.scanConfig,
            permissionStatus = uiState.permissionStatus,
            onToggleCategory = onToggleConfigCategory,
            onSetMinSize = onSetMinFileSize,
            onSetIgnoreHidden = onSetIgnoreHidden,
            onPickCustomFolder = onPickCustomFolder,
            onClearCustomFolder = onClearCustomFolder,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            onDismiss = onDismissSettings
        )
    }
}

@Composable
private fun PermissionRequiredCard(
    onGrantMedia: () -> Unit,
    onPickFolder: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Permissão necessária para buscar duplicados",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = "O DupZero analisa os arquivos localmente no seu aparelho — nenhum dado sai do seu celular.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onGrantMedia) {
                    Text("Permitir acesso")
                }
                OutlinedButton(onClick = onPickFolder) {
                    Text("Escolher pasta")
                }
            }
        }
    }
}

@Composable
private fun PartialAccessBanner(
    onExpandAccess: () -> Unit,
    onRequestAllFiles: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Acesso parcial à galeria",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Apenas itens selecionados serão analisados. Libere acesso completo para encontrar tudo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            TextButton(onClick = onExpandAccess) {
                Text("Expandir")
            }
        }
    }
}

@Composable
private fun HeroDashboardCard(
    uiState: DupZeroUiState,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val summary = uiState.summary
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.secondaryContainer
        )
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(20.dp)
        ) {
            when {
                uiState.isScanning -> {
                    val progress = uiState.scanProgress
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = progress.stage.labelPt,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (progress.stage == ScanStage.PARTIAL_HASHING ||
                            progress.stage == ScanStage.FULL_HASHING
                        ) {
                            LinearProgressIndicator(
                                progress = { progress.fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Text(
                                text = "${progress.processedFiles} de ${progress.candidateFiles} candidatos verificados",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Text(
                                text = "${progress.totalIndexed} arquivo(s) indexado(s)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        progress.currentFileName?.let { fileName ->
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            )
                        }
                        OutlinedButton(onClick = onCancelScan) {
                            Text("Cancelar análise")
                        }
                    }
                }

                summary != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = if (summary.duplicateGroups.isEmpty()) {
                                        "Tudo limpo!"
                                    } else {
                                        Formatters.formatBytes(summary.totalRecoverableBytes)
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = if (summary.duplicateGroups.isEmpty()) {
                                        "Nenhum duplicado encontrado"
                                    } else {
                                        "recuperáveis em ${summary.totalDuplicateFiles} cópias extras (${summary.duplicateGroups.size} grupos)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            FilledTonalButton(onClick = onStartScan) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reanalisar")
                            }
                        }

                        val scopeLabel = uiState.scanConfig.customFolderName ?: "Armazenamento do aparelho"
                        Text(
                            text = "${summary.totalFilesScanned} arquivos analisados em ${
                                Formatters.formatDuration(summary.durationMs)
                            } • $scopeLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Libere espaço com segurança",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Comparação exata via SHA-256 em 3 etapas: identifica cópias idênticas de fotos, vídeos, áudios e documentos sem falsos positivos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                        )
                        if (uiState.scanConfig.customFolderName != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = "Pasta: ${uiState.scanConfig.customFolderName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onStartScan) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Analisar agora")
                            }
                            OutlinedButton(onClick = onOpenSettings) {
                                Text("Filtros")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartStrategySelectorBar(
    current: KeepStrategy,
    onSelect: (KeepStrategy) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Seleção inteligente",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KeepStrategy.entries.forEach { strategy ->
                FilterChip(
                    selected = current == strategy,
                    onClick = { onSelect(strategy) },
                    label = { Text(strategy.titlePt) }
                )
            }
        }
    }
}

@Composable
private fun SearchAndFilterBar(
    uiState: DupZeroUiState,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onSelectSort: (SortOrder) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val allGroups = uiState.summary?.duplicateGroups.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Buscar arquivo ou pasta…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Limpar busca")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            )

            Box {
                FilledTonalButton(
                    onClick = { sortMenuExpanded = true },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Ordenar",
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    SortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = order.labelPt,
                                    fontWeight = if (uiState.sortOrder == order) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectSort(order)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.selectedCategoryFilter == null,
                onClick = { onSelectCategory(null) },
                label = { Text("Tudo (${allGroups.size})") }
            )
            FileCategory.entries.forEach { category ->
                val count = allGroups.count { it.category == category }
                if (count > 0) {
                    FilterChip(
                        selected = uiState.selectedCategoryFilter == category,
                        onClick = {
                            onSelectCategory(
                                if (uiState.selectedCategoryFilter == category) null else category
                            )
                        },
                        label = { Text("${category.labelPt} ($count)") }
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomDeleteBar(
    selectedCount: Int,
    selectedBytes: Long,
    isDeleting: Boolean,
    onClear: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$selectedCount selecionado(s)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Liberar ${Formatters.formatBytes(selectedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            TextButton(
                onClick = onClear,
                enabled = !isDeleting
            ) {
                Text("Limpar")
            }
            Spacer(modifier = Modifier.width(6.dp))
            Button(
                onClick = onDelete,
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isDeleting) "Removendo…" else "Remover")
            }
        }
    }
}

@Composable
private fun CleanDeviceCelebrationCard(
    totalScanned: Int,
    durationMs: Long,
    onRescan: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Text(
                text = "Seu armazenamento está organizado!",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Verificamos $totalScanned arquivo(s) em ${Formatters.formatDuration(durationMs)} e não encontramos cópias duplicadas.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            OutlinedButton(onClick = onRescan) {
                Text("Analisar novamente")
            }
        }
    }
}

@Composable
private fun EmptyFilterState(onReset: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Nenhum grupo corresponde ao filtro",
            style = MaterialTheme.typography.titleMedium
        )
        TextButton(onClick = onReset) {
            Text("Limpar filtros")
        }
    }
}

@Composable
private fun DeveloperAttributionFooter() {
    val uriHandler = LocalUriHandler.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Desenvolvido por ${AppMetadata.AUTHOR_NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "github.com/Leandromeda/DupZero",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(onClick = { uriHandler.openUri(AppMetadata.REPOSITORY_URL) }) {
                Text("GitHub")
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Abrir GitHub de Leandromeda",
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

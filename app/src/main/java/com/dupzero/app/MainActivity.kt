package com.dupzero.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.dupzero.app.data.PermissionHelper
import com.dupzero.app.ui.screens.DupZeroScreen
import com.dupzero.app.ui.state.DupZeroViewModel
import com.dupzero.app.ui.theme.DupZeroTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val imageLoader = ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
        Coil.setImageLoader(imageLoader)

        setContent {
            DupZeroTheme {
                val vm: DupZeroViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    vm.onStartupRuntimePermissionsHandled()
                }

                // Request runtime storage/media permissions right at app startup,
                // then prompt for full-device All Files Access if needed.
                LaunchedEffect(Unit) {
                    if (vm.shouldRequestStartupRuntimePermissions()) {
                        permissionLauncher.launch(PermissionHelper.requiredRuntimePermissions())
                    } else {
                        vm.onStartupRuntimePermissionsHandled()
                    }
                }

                val folderPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) {
                        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        runCatching {
                            context.contentResolver.takePersistableUriPermission(uri, flags)
                        }
                        val folderName = DocumentFile.fromTreeUri(context, uri)?.name
                            ?: uri.lastPathSegment
                        vm.setCustomFolder(uri, folderName)
                    }
                }

                val deleteConfirmationLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    vm.onSystemDeleteConfirmationResult(result.resultCode == Activity.RESULT_OK)
                }

                LaunchedEffect(uiState.pendingDeleteIntent) {
                    val sender = uiState.pendingDeleteIntent
                    if (sender != null) {
                        vm.onPendingDeleteIntentLaunched()
                        deleteConfirmationLauncher.launch(
                            IntentSenderRequest.Builder(sender).build()
                        )
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            vm.refreshPermissions()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                DupZeroScreen(
                    uiState = uiState,
                    onRequestPermissions = {
                        permissionLauncher.launch(PermissionHelper.requiredRuntimePermissions())
                    },
                    onRequestAllFilesAccess = {
                        runCatching {
                            context.startActivity(PermissionHelper.createAllFilesAccessIntent(context))
                        }
                    },
                    onDismissAllFilesPrompt = vm::dismissAllFilesPrompt,
                    onPickCustomFolder = { folderPickerLauncher.launch(null) },
                    onClearCustomFolder = { vm.setCustomFolder(null, null) },
                    onStartScan = vm::startScan,
                    onCancelScan = vm::cancelScan,
                    onToggleFile = vm::toggleFileSelection,
                    onApplyKeepStrategy = vm::applyKeepStrategy,
                    onClearSelection = vm::clearSelection,
                    onToggleGroupCollapse = vm::toggleGroupCollapsed,
                    onSetCategoryFilter = vm::setCategoryFilter,
                    onSetSortOrder = vm::setSortOrder,
                    onSetSearchQuery = vm::setSearchQuery,
                    onPreviewFile = vm::openPreview,
                    onDismissPreview = vm::closePreview,
                    onRequestSingleDelete = vm::requestSingleDelete,
                    onConfirmSingleDelete = vm::confirmSingleDelete,
                    onDismissSingleDelete = vm::dismissSingleDelete,
                    onOpenSettings = vm::openSettings,
                    onDismissSettings = vm::closeSettings,
                    onToggleConfigCategory = vm::toggleConfigCategory,
                    onSetMinFileSize = vm::setMinFileSize,
                    onSetIgnoreHidden = vm::setIgnoreHiddenFiles,
                    onRequestDelete = vm::requestDeleteConfirmation,
                    onConfirmDelete = vm::executeDeleteSelected,
                    onDismissDeleteDialog = vm::dismissDeleteConfirmation,
                    onSnackbarShown = vm::clearSnackbar
                )
            }
        }
    }
}

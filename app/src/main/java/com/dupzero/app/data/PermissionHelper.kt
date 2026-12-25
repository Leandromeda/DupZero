package com.dupzero.app.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatus(
    val hasAnyMediaOrStorageAccess: Boolean,
    val hasFullMediaAccess: Boolean,
    val isPartialMediaAccess: Boolean,
    val hasAllFilesAccess: Boolean
)

object PermissionHelper {

    fun checkStatus(context: Context): PermissionStatus {
        val allFiles = hasAllFilesAccess()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val images = isGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
            val video = isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
            val audio = isGranted(context, Manifest.permission.READ_MEDIA_AUDIO)
            val partialVisual = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

            val fullMedia = images && video && audio
            val anyMedia = images || video || audio || partialVisual
            return PermissionStatus(
                hasAnyMediaOrStorageAccess = anyMedia || allFiles,
                hasFullMediaAccess = fullMedia || allFiles,
                isPartialMediaAccess = partialVisual && !(images && video) && !allFiles,
                hasAllFilesAccess = allFiles
            )
        }

        val readStorage = isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        return PermissionStatus(
            hasAnyMediaOrStorageAccess = readStorage || allFiles,
            hasFullMediaAccess = readStorage || allFiles,
            isPartialMediaAccess = false,
            hasAllFilesAccess = allFiles
        )
    }

    fun hasAllFilesAccess(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            Environment.isExternalStorageManager()
    }

    fun requiredRuntimePermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    fun createAllFilesAccessIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            if (appIntent.resolveActivity(context.packageManager) != null) {
                return appIntent
            }
            val generalIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            if (generalIntent.resolveActivity(context.packageManager) != null) {
                return generalIntent
            }
        }
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    private fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }
}

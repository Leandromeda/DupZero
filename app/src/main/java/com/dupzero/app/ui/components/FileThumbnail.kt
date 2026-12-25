package com.dupzero.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dupzero.app.domain.model.FileCategory
import com.dupzero.app.domain.model.ScannedFile

@Composable
fun FileThumbnail(
    file: ScannedFile,
    size: Dp = 52.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    val isVisualMedia = file.category == FileCategory.IMAGES || file.category == FileCategory.VIDEOS

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(categoryContainerColor(file.category)),
        contentAlignment = Alignment.Center
    ) {
        if (isVisualMedia) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(file.contentUri)
                    .crossfade(true)
                    .build(),
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (file.category == FileCategory.VIDEOS) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircleFilled,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        } else {
            Icon(
                imageVector = categoryIcon(file.category),
                contentDescription = file.category.labelPt,
                tint = categoryIconTint(file.category),
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}

fun categoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.IMAGES -> Icons.Rounded.Image
    FileCategory.VIDEOS -> Icons.Rounded.VideoFile
    FileCategory.AUDIO -> Icons.Rounded.AudioFile
    FileCategory.DOCUMENTS -> Icons.Rounded.Description
    FileCategory.OTHERS -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

@Composable
fun categoryContainerColor(category: FileCategory): Color = when (category) {
    FileCategory.IMAGES -> MaterialTheme.colorScheme.primaryContainer
    FileCategory.VIDEOS -> MaterialTheme.colorScheme.tertiaryContainer
    FileCategory.AUDIO -> MaterialTheme.colorScheme.secondaryContainer
    FileCategory.DOCUMENTS -> MaterialTheme.colorScheme.surfaceContainerHighest
    FileCategory.OTHERS -> MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
fun categoryIconTint(category: FileCategory): Color = when (category) {
    FileCategory.IMAGES -> MaterialTheme.colorScheme.onPrimaryContainer
    FileCategory.VIDEOS -> MaterialTheme.colorScheme.onTertiaryContainer
    FileCategory.AUDIO -> MaterialTheme.colorScheme.onSecondaryContainer
    FileCategory.DOCUMENTS -> MaterialTheme.colorScheme.primary
    FileCategory.OTHERS -> MaterialTheme.colorScheme.onSurfaceVariant
}

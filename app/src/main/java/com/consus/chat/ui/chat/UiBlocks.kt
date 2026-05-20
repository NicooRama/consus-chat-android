package com.consus.chat.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import coil.compose.AsyncImage
import com.consus.chat.data.api.UiBlockDto
import kotlinx.serialization.json.Json

internal val uiJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Composable
fun UiBlockView(block: UiBlockDto, modifier: Modifier = Modifier) {
    when (block.component) {
        "card" -> UiBlockCard(block, modifier)
        "card-row" -> UiBlockCardRow(block, modifier)
    }
}

/**
 * Like [AsyncImage], but renders a tinted icon placeholder when running inside Studio's
 * static preview (no network, Coil short-circuits via [LocalInspectionMode]).
 */
@Composable
internal fun PreviewSafeAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    if (LocalInspectionMode.current) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    } else {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    }
}

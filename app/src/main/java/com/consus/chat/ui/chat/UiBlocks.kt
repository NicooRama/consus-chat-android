package com.consus.chat.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

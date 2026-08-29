package com.consus.chat.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import coil.compose.AsyncImage
import com.consus.chat.data.api.UiBlockDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Wear rendering for the backend's `ui_blocks`. The schema is the same two components the
 * phone handles (`card`, `card-row`, nestable), laid out for a round 1.4" screen: smaller
 * art, tighter padding, no tap affordance since nothing here is interactive.
 *
 * These blocks are never spoken — the TTS queue is fed only from `token` events.
 */
private val uiJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Serializable
private data class CardProps(
    val title: String = "",
    val description: String? = null,
    val icon: String? = null,
    val items: List<UiBlockDto> = emptyList(),
)

@Serializable
private data class CardRowProps(
    val title: String = "",
    val description: String = "",
    val icon: String? = null,
)

@Composable
fun WearUiBlock(block: UiBlockDto, modifier: Modifier = Modifier) {
    when (block.component) {
        "card" -> WearCard(block, modifier)
        "card-row" -> WearCardRow(block, modifier)
        // Unknown components are skipped rather than rendered as debris.
        else -> Unit
    }
}

@Composable
private fun WearCard(block: UiBlockDto, modifier: Modifier = Modifier) {
    val props = remember(block) {
        runCatching { uiJson.decodeFromJsonElement(CardProps.serializer(), block.props) }
            .getOrNull()
    } ?: return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colors.surface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!props.icon.isNullOrBlank()) {
                AsyncImage(
                    model = props.icon,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                if (props.title.isNotBlank()) {
                    Text(
                        text = props.title,
                        style = MaterialTheme.typography.button,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (!props.description.isNullOrBlank()) {
                    Text(
                        text = props.description,
                        style = MaterialTheme.typography.caption3,
                        color = MaterialTheme.colors.onSurfaceVariant,
                    )
                }
            }
        }
        props.items.forEach { item -> WearUiBlock(item) }
    }
}

@Composable
private fun WearCardRow(block: UiBlockDto, modifier: Modifier = Modifier) {
    val props = remember(block) {
        runCatching { uiJson.decodeFromJsonElement(CardRowProps.serializer(), block.props) }
            .getOrNull()
    } ?: return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colors.secondary)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!props.icon.isNullOrBlank()) {
            AsyncImage(
                model = props.icon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )
            Spacer(Modifier.width(7.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            if (props.description.isNotBlank()) {
                Text(
                    text = props.description,
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurfaceVariant,
                )
            }
            Text(
                text = props.title,
                style = MaterialTheme.typography.caption1,
            )
        }
    }
}

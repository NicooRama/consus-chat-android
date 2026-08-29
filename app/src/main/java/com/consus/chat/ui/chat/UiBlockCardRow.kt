package com.consus.chat.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consus.chat.data.api.UiBlockDto
import com.consus.chat.ui.theme.ConsusChatTheme
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class CardRowProps(
    val title: String = "",
    val description: String = "",
    val icon: String? = null,
)

@Composable
fun UiBlockCardRow(block: UiBlockDto, modifier: Modifier = Modifier) {
    val props = remember(block) {
        runCatching {
            uiJson.decodeFromJsonElement(CardRowProps.serializer(), block.props)
        }.getOrNull()
    } ?: return

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!props.icon.isNullOrBlank()) {
                PreviewSafeAsyncImage(
                    model = props.icon,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                if (props.description.isNotBlank()) {
                    Text(
                        text = props.description,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 10.sp,
                        color = Color(0xFF444444)
                    )
                }
                Text(
                    text = props.title,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Preview(showBackground = true, name = "UiBlockCardRow — Repeat Ball")
@Composable
private fun UiBlockCardRowPreview() {
    val sample = UiBlockDto(
        component = "card-row",
        props = buildJsonObject {
            put("title", "Repeat Ball")
            put("icon", "https://i.imgur.com/RqSOGo6.png")
        },
    )
    ConsusChatTheme {
        UiBlockCardRow(block = sample, modifier = Modifier.padding(12.dp))
    }
}

@Preview(showBackground = true, name = "UiBlockCardRow — Repeat Ball")
@Composable
private fun UiBlockCardRowWithDescriptionPreview() {
    val sample = UiBlockDto(
        component = "card-row",
        props = buildJsonObject {
            put("title", "4")
            put("description", "Nivel")
            put("icon", "https://i.imgur.com/RqSOGo6.png")
        },
    )
    ConsusChatTheme {
        UiBlockCardRow(block = sample, modifier = Modifier.padding(12.dp))
    }
}

@Preview(showBackground = true, name = "UiBlockCardRow — no icon")
@Composable
private fun UiBlockCardRowNoIconPreview() {
    val sample = UiBlockDto(
        component = "card-row",
        props = buildJsonObject { put("title", "Quick Claw") },
    )
    ConsusChatTheme {
        UiBlockCardRow(block = sample, modifier = Modifier.padding(12.dp))
    }
}
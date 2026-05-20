package com.consus.chat.ui.chat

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.consus.chat.data.api.UiBlockDto
import com.consus.chat.ui.theme.ConsusChatTheme
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class CardProps(
    val title: String = "",
    val description: String? = null,
    val icon: String? = null,
    val items: List<UiBlockDto> = emptyList(),
)

@Composable
fun UiBlockCard(block: UiBlockDto, modifier: Modifier = Modifier) {
    val props = remember(block) {
        runCatching {
            uiJson.decodeFromJsonElement(CardProps.serializer(), block.props)
        }.getOrNull()
    } ?: return

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!props.icon.isNullOrBlank()) {
                    AsyncImage(
                        model = props.icon,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    if (props.title.isNotBlank()) {
                        Text(
                            text = props.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (!props.description.isNullOrBlank()) {
                        Text(
                            text = props.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (props.items.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    props.items.forEach { item -> UiBlockView(item) }
                }
            }
        }
    }
}

@Preview(showBackground = true, name = "UiBlockCard — Charmander")
@Composable
private fun UiBlockCardPreview() {
    val sample = UiBlockDto(
        component = "card",
        props = buildJsonObject {
            put("title", "Charmander")
            put("description", "#4")
            put(
                "icon",
                "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/other/official-artwork/4.png",
            )
            put("items", buildJsonArray {
                add(buildJsonObject {
                    put("component", "card-row")
                    put("props", buildJsonObject {
                        put("title", "Repeat Ball")
                        put("icon", "https://i.imgur.com/RqSOGo6.png")
                    })
                })
                add(buildJsonObject {
                    put("component", "card-row")
                    put("props", buildJsonObject {
                        put("title", "Charcoal")
                        put("icon", "https://i.imgur.com/RqSOGo6.png")
                    })
                })
            })
        },
    )
    ConsusChatTheme {
        UiBlockCard(block = sample, modifier = Modifier.padding(12.dp))
    }
}

@Preview(showBackground = true, name = "UiBlockCard — no items")
@Composable
private fun UiBlockCardNoItemsPreview() {
    val sample = UiBlockDto(
        component = "card",
        props = buildJsonObject {
            put("title", "Bulbasaur")
            put("description", "#1")
        },
    )
    ConsusChatTheme {
        UiBlockCard(block = sample, modifier = Modifier.padding(12.dp))
    }
}

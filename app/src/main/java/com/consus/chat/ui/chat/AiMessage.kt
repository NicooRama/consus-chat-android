package com.consus.chat.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.consus.chat.data.api.UiBlockDto
import dev.jeziellago.compose.markdowntext.MarkdownText
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
fun AiMessage(msg: Message, modifier: Modifier = Modifier) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val showThinking = msg.content.isEmpty() && msg.uiBlocks.isEmpty() && msg.streaming

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showThinking) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = textColor,
                )
                Spacer(Modifier.width(8.dp))
                Text(msg.phase ?: "Thinking…", color = textColor)
            }
        } else if (msg.content.isNotEmpty() || msg.streaming) {
            MarkdownText(
                markdown = msg.content + if (msg.streaming) " ▍" else "",
                style = MaterialTheme.typography.bodyMedium.copy(color = textColor),
            )
        }
        msg.uiBlocks.forEach { block -> UiBlockView(block) }
    }
}

@Preview(showBackground = true, widthDp = 360, name = "AiMessage — text")
@Composable
private fun AiMessageTextPreview() {
    Surface {
        AiMessage(
            msg = Message(
                role = Role.Assistant,
                content = "**Charmander** is a Fire-type Pokémon introduced in Generation I.",
            ),
            modifier = Modifier.padding(8.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 360, name = "AiMessage — thinking")
@Composable
private fun AiMessageThinkingPreview() {
    Surface {
        AiMessage(
            msg = Message(
                role = Role.Assistant,
                content = "",
                streaming = true,
                phase = "Looking up Charmander…",
            ),
            modifier = Modifier.padding(8.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 360, name = "AiMessage — with card")
@Composable
private fun AiMessageWithCardPreview() {
    val card = UiBlockDto(
        component = "card",
        props = buildJsonObject {
            put("title", "Charmander")
            put("description", "#4")
        },
    )
    Surface {
        AiMessage(
            msg = Message(
                role = Role.Assistant,
                content = "Here's what I found:",
                uiBlocks = listOf(card),
            ),
            modifier = Modifier.padding(8.dp),
        )
    }
}

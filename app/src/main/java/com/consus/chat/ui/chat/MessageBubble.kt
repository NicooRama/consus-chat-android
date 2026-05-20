package com.consus.chat.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.consus.chat.ui.theme.ConsusChatTheme

@Composable
fun MessageBubble(
    msg: Message,
    audio: AudioPlaybackState,
    onToggleAudio: () -> Unit,
    onSeekAudio: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (msg.role == Role.User) {
        UserBubble(
            msg = msg,
            audio = audio,
            onToggleAudio = onToggleAudio,
            onSeekAudio = onSeekAudio,
            modifier = modifier,
        )
    } else {
        AiMessage(msg = msg, modifier = modifier)
    }
}

@Preview(showBackground = true, widthDp = 360, name = "MessageBubble — conversation")
@Composable
private fun MessageBubbleConversationPreview() {
    val messages = listOf(
        Message(role = Role.User, content = "What's Charmander's number?"),
        Message(role = Role.Assistant, content = "Charmander is **#4** in the Pokédex."),
        Message(role = Role.User, content = "Thanks!"),
    )
    ConsusChatTheme {
        Surface {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                messages.forEach {
                    MessageBubble(
                        msg = it,
                        audio = AudioPlaybackState(),
                        onToggleAudio = {},
                        onSeekAudio = {},
                    )
                }
            }
        }
    }
}

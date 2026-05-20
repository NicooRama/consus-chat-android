package com.consus.chat.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.consus.chat.ui.theme.ConsusChatTheme

@Composable
fun UserBubble(
    msg: Message,
    audio: AudioPlaybackState,
    onToggleAudio: () -> Unit,
    onSeekAudio: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bubbleColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onPrimary

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = 16.dp,
                bottomEnd = 4.dp,
            ),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (msg.audioPath != null) {
                    val isCurrent = audio.playingMessageId == msg.id
                    AudioPlayerRow(
                        isPlaying = isCurrent && audio.isPlaying,
                        positionMs = if (isCurrent) audio.positionMs else 0,
                        durationMs = if (isCurrent && audio.durationMs > 0) audio.durationMs else msg.audioDurationMs,
                        tint = textColor,
                        onToggle = onToggleAudio,
                        onSeek = onSeekAudio,
                    )
                } else {
                    Text(msg.content, color = textColor)
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, name = "UserBubble — text")
@Composable
private fun UserBubbleTextPreview() {
    ConsusChatTheme {
        Surface {
            UserBubble(
                msg = Message(role = Role.User, content = "Hey, can you tell me about Charmander?"),
                audio = AudioPlaybackState(),
                onToggleAudio = {},
                onSeekAudio = {},
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, name = "UserBubble — audio")
@Composable
private fun UserBubbleAudioPreview() {
    val msg = Message(
        role = Role.User,
        content = "",
        audioPath = "/fake/path.m4a",
        audioDurationMs = 6_500,
    )
    ConsusChatTheme {
        Surface {
            UserBubble(
                msg = msg,
                audio = AudioPlaybackState(
                    playingMessageId = msg.id,
                    positionMs = 2_500,
                    durationMs = 6_500,
                    isPlaying = true,
                ),
                onToggleAudio = {},
                onSeekAudio = {},
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

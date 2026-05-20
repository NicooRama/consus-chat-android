package com.consus.chat.ui.chat

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.consus.chat.ui.theme.ConsusChatTheme

@Composable
fun AudioPlayerRow(
    isPlaying: Boolean,
    positionMs: Int,
    durationMs: Int,
    tint: Color,
    onToggle: () -> Unit,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs.coerceAtLeast(0)
    val position = positionMs.coerceIn(0, duration)
    val progress = if (duration > 0) position.toFloat() / duration else 0f
    val display = if (isPlaying || position > 0) position else duration

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.width(220.dp),
    ) {
        IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = tint,
            )
        }
        Spacer(Modifier.width(6.dp))
        Slider(
            value = progress,
            onValueChange = { v -> if (duration > 0) onSeek((v * duration).toInt()) },
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint,
                inactiveTrackColor = tint.copy(alpha = 0.35f),
            ),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = formatMillis(display),
            color = tint,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private fun formatMillis(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

@Preview(showBackground = true, name = "AudioPlayerRow — playing")
@Composable
private fun AudioPlayerRowPlayingPreview() {
    ConsusChatTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            AudioPlayerRow(
                isPlaying = true,
                positionMs = 4_300,
                durationMs = 12_000,
                tint = MaterialTheme.colorScheme.onPrimary,
                onToggle = {},
                onSeek = {},
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

@Preview(showBackground = true, name = "AudioPlayerRow — paused")
@Composable
private fun AudioPlayerRowPausedPreview() {
    ConsusChatTheme {
        Surface(color = MaterialTheme.colorScheme.primary) {
            AudioPlayerRow(
                isPlaying = false,
                positionMs = 0,
                durationMs = 9_000,
                tint = MaterialTheme.colorScheme.onPrimary,
                onToggle = {},
                onSeek = {},
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

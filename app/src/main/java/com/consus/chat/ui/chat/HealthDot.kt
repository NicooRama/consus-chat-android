package com.consus.chat.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.consus.chat.data.api.HealthStatus
import com.consus.chat.ui.theme.ConsusChatTheme

@Composable
fun HealthDot(status: HealthStatus, onClick: () -> Unit) {
    val color = when (status) {
        HealthStatus.Ok -> Color(0xFF22C55E)
        HealthStatus.Degraded -> Color(0xFFF59E0B)
        HealthStatus.Unreachable -> Color(0xFFEF4444)
        HealthStatus.Checking -> MaterialTheme.colorScheme.onSurfaceVariant
        HealthStatus.Unknown -> MaterialTheme.colorScheme.outline
    }
    val label = when (status) {
        HealthStatus.Ok -> "API healthy — tap to recheck"
        HealthStatus.Degraded -> "API degraded — tap to recheck"
        HealthStatus.Unreachable -> "API unreachable — tap to recheck"
        HealthStatus.Checking -> "Checking API…"
        HealthStatus.Unknown -> "API status unknown — tap to check"
    }
    Box(
        modifier = Modifier
            .size(10.dp)
            .background(color = color, shape = CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
    )
}

@Preview(showBackground = true, name = "HealthDot — all states")
@Composable
private fun SingleHealthDotPreview() {
    ConsusChatTheme {
        Surface {
            Column(
                modifier = Modifier.padding(8.dp)
            ) {
                HealthDot(status = HealthStatus.Ok, onClick = {})
            }
        }
    }
}

@Preview(showBackground = true, name = "HealthDot — all states")
@Composable
private fun HealthDotPreview() {
    ConsusChatTheme {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HealthStatus.entries.forEach { status ->
                    HealthDot(status = status, onClick = {})
                }
            }
        }
    }
}
package com.consus.chat.wear.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.ToggleChip
import androidx.wear.compose.material.ToggleChipDefaults
import com.consus.chat.wear.VoiceUiState
import com.consus.chat.wear.data.SttMode

@Composable
fun WatchSettingsScreen(
    state: VoiceUiState,
    onSttMode: (SttMode) -> Unit,
    onAutoStopOnSilence: (Boolean) -> Unit,
    onResync: () -> Unit,
    onNewSession: () -> Unit,
) {
    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
        ) {
            item {
                Text(
                    text = "Ajustes",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.title3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                ToggleChip(
                    checked = state.sttMode == SttMode.OnDevice,
                    onCheckedChange = { onDevice ->
                        onSttMode(if (onDevice) SttMode.OnDevice else SttMode.Backend)
                    },
                    label = { Text("Transcribir acá") },
                    secondaryLabel = {
                        Text(
                            if (state.sttMode == SttMode.OnDevice) {
                                "Voz a texto en el reloj"
                            } else {
                                "Audio al backend (Whisper)"
                            }
                        )
                    },
                    toggleControl = {
                        Switch(
                            checked = state.sttMode == SttMode.OnDevice,
                            enabled = true,
                        )
                    },
                    colors = ToggleChipDefaults.toggleChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                ToggleChip(
                    checked = state.autoStopOnSilence,
                    onCheckedChange = onAutoStopOnSilence,
                    label = { Text("Cortar por silencio") },
                    secondaryLabel = {
                        Text(
                            if (state.sttMode == SttMode.OnDevice) {
                                "El dictado ya corta solo"
                            } else {
                                "Envía al dejar de hablar"
                            }
                        )
                    },
                    toggleControl = { Switch(checked = state.autoStopOnSilence) },
                    colors = ToggleChipDefaults.toggleChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Chip(
                    label = { Text(if (state.syncing) "Sincronizando…" else "Traer del teléfono") },
                    secondaryLabel = state.syncMessage?.let { { Text(it) } },
                    colors = ChipDefaults.secondaryChipColors(),
                    enabled = !state.syncing,
                    onClick = onResync,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Chip(
                    label = { Text("Nueva conversación") },
                    secondaryLabel = { Text("Olvida el contexto actual") },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = onNewSession,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Text(
                    text = state.baseUrl.ifBlank { "Sin backend configurado" },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.caption3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Text(
                    text = if (state.configured) "API key cargada" else "Falta la API key",
                    textAlign = TextAlign.Center,
                    color = if (state.configured) {
                        MaterialTheme.colors.onBackground
                    } else {
                        MaterialTheme.colors.error
                    },
                    style = MaterialTheme.typography.caption3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

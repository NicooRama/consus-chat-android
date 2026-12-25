package com.consus.chat.wear.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.consus.chat.wear.R
import com.consus.chat.wear.Stage
import com.consus.chat.wear.VoiceUiState
import com.consus.chat.wear.data.SttMode
import com.consus.chat.wear.sync.TurnRoute

/**
 * The whole watch app in one screen: a status line, one big button, and whatever the
 * assistant is saying. Everything else lives behind the settings chip at the bottom.
 */
@Composable
fun VoiceScreen(
    state: VoiceUiState,
    onMicTap: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
        ) {
            item {
                Text(
                    text = statusLabel(state),
                    textAlign = TextAlign.Center,
                    color = if (state.error != null) {
                        MaterialTheme.colors.error
                    } else {
                        MaterialTheme.colors.onBackground
                    },
                    style = MaterialTheme.typography.caption1,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item { MicButton(state.stage, onMicTap) }

            if (state.transcript.isNotBlank()) {
                item {
                    Text(
                        text = state.transcript,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colors.primary,
                        style = MaterialTheme.typography.caption2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Which way the recording went out. Only ever set on a backend-transcription
            // turn, and worth showing: the two routes have very different latency, so
            // "why was that slow" is answerable at a glance.
            state.route?.let { route ->
                item {
                    Text(
                        text = stringResource(
                            if (route == TurnRoute.Phone) R.string.route_phone else R.string.route_direct
                        ),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.caption3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Cards land just before the narration, matching the order the backend emits
            // them in. They are shown, never spoken.
            state.blocks.forEach { block ->
                item {
                    WearUiBlock(block, modifier = Modifier.padding(top = 4.dp))
                }
            }

            if (state.answer.isNotBlank()) {
                item {
                    Text(
                        text = state.answer,
                        textAlign = TextAlign.Start,
                        style = MaterialTheme.typography.body2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )
                }
            }

            if (!state.configured) {
                item {
                    Text(
                        text = stringResource(R.string.not_configured),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.caption3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                Chip(
                    label = { Text(stringResource(R.string.settings)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    colors = ChipDefaults.secondaryChipColors(),
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun MicButton(stage: Stage, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        if (stage == Stage.Thinking) {
            CircularProgressIndicator(
                modifier = Modifier.size(72.dp),
                strokeWidth = 3.dp,
            )
        }
        Button(
            onClick = onClick,
            modifier = Modifier.size(60.dp),
            colors = if (stage == Stage.Idle) {
                ButtonDefaults.primaryButtonColors()
            } else {
                ButtonDefaults.secondaryButtonColors()
            },
        ) {
            Icon(
                painter = painterResource(
                    if (stage == Stage.Idle) R.drawable.ic_mic else R.drawable.ic_stop
                ),
                contentDescription = stringResource(
                    if (stage == Stage.Idle) R.string.mic else R.string.stop
                ),
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun statusLabel(state: VoiceUiState): String {
    state.error?.let { return it }
    return when (state.stage) {
        Stage.Idle -> stringResource(R.string.tap_to_speak)
        Stage.Listening -> when (state.activeMode) {
            SttMode.OnDevice -> stringResource(R.string.listening)
            SttMode.Backend -> stringResource(R.string.tap_to_send)
        }
        Stage.Thinking -> state.progress.ifBlank { stringResource(R.string.thinking) }
        Stage.Speaking -> stringResource(R.string.speaking)
    }
}

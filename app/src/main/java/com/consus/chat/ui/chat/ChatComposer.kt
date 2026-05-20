package com.consus.chat.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.consus.chat.audio.AudioRecorder
import com.consus.chat.audio.SpeechTranscriber
import com.consus.chat.ui.theme.ConsusChatTheme
import java.io.File

@Composable
fun ChatComposer(
    sending: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onSendAudio: (File) -> Unit,
) {
    val context = LocalContext.current
    val recorder = remember { AudioRecorder(context) }
    val transcriber = remember { SpeechTranscriber(context) }
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    // While transcribing we replace `draft` with the live partial text; we restore the
    // original prefix when finishing so we don't clobber whatever the user already typed.
    var draftBeforeTranscribe by remember { mutableStateOf("") }

    DisposableEffect(transcriber) {
        onDispose { transcriber.destroy() }
    }

    fun startTranscribing() {
        if (transcribing || recording) return
        draftBeforeTranscribe = draft
        transcribing = true
        transcriber.start(
            onPartial = { partial ->
                onDraftChange(mergeTranscript(draftBeforeTranscribe, partial))
            },
            onFinal = { final ->
                onDraftChange(mergeTranscript(draftBeforeTranscribe, final))
            },
            onError = { /* surfaced via end-of-stream; partial draft is preserved */ },
            onEnd = { transcribing = false },
        )
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && !recording) {
            recording = true
            runCatching { recorder.start() }
        }
    }

    val transcribePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) startTranscribing() }

    Surface(
        tonalElevation = 2.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.navigationBars.union(WindowInsets.ime),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            TextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp, max = 160.dp),
                placeholder = { Text(if (transcribing) "Listening…" else "Message Consus…") },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                shape = RoundedCornerShape(20.dp),
                enabled = !recording,
                readOnly = transcribing,
                maxLines = 6,
                trailingIcon = if (recording) null else ({
                    IconButton(
                        onClick = {
                            if (transcribing) {
                                transcriber.stop()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startTranscribing()
                                else transcribePermissionLauncher.launch(
                                    Manifest.permission.RECORD_AUDIO,
                                )
                            }
                        },
                        enabled = !sending,
                    ) {
                        Icon(
                            imageVector = if (transcribing) Icons.Default.Stop
                            else Icons.Default.RecordVoiceOver,
                            contentDescription = if (transcribing) "Stop dictation"
                            else "Dictate to text",
                        )
                    }
                }),
            )
            Spacer(Modifier.width(6.dp))

            if (draft.isNotBlank() && !recording && !transcribing) {
                FilledIconButton(
                    onClick = onSend,
                    enabled = !sending,
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Send")
                }
            } else if (!transcribing) {
                FilledIconButton(
                    onClick = {
                        if (recording) {
                            recording = false
                            val file = recorder.stop()
                            if (file != null && file.length() > 0L) onSendAudio(file)
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                recording = true
                                runCatching { recorder.start() }
                            } else {
                                recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    enabled = !sending,
                ) {
                    Icon(
                        if (recording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (recording) "Stop recording" else "Record",
                    )
                }
            }
        }
    }
}

private fun mergeTranscript(prefix: String, transcript: String): String {
    if (transcript.isBlank()) return prefix
    if (prefix.isBlank()) return transcript
    return if (prefix.endsWith(' ')) prefix + transcript else "$prefix $transcript"
}

@Preview(showBackground = true, widthDp = 360, name = "ChatComposer — empty")
@Composable
private fun ChatComposerEmptyPreview() {
    ConsusChatTheme {
        ChatComposer(
            sending = false,
            draft = "",
            onDraftChange = {},
            onSend = {},
            onSendAudio = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, name = "ChatComposer — with draft")
@Composable
private fun ChatComposerWithDraftPreview() {
    ConsusChatTheme {
        ChatComposer(
            sending = false,
            draft = "Tell me about Charmander",
            onDraftChange = {},
            onSend = {},
            onSendAudio = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, name = "ChatComposer — sending")
@Composable
private fun ChatComposerSendingPreview() {
    ConsusChatTheme {
        ChatComposer(
            sending = true,
            draft = "Tell me about Charmander",
            onDraftChange = {},
            onSend = {},
            onSendAudio = {},
        )
    }
}

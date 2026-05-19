package com.consus.chat.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.consus.chat.audio.AudioRecorder
import com.consus.chat.audio.SpeechTranscriber
import com.consus.chat.data.api.HealthStatus
import com.consus.chat.ui.theme.ConsusChatTheme
import dev.jeziellago.compose.markdowntext.MarkdownText
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val snackbarHost = remember { SnackbarHostState() }
    var draft by remember { mutableStateOf("") }
    var historyOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.content?.length) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHost.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Consus Chat", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(10.dp))
                        HealthDot(
                            status = state.health,
                            onClick = { viewModel.refreshHealth() },
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.newChat() }) {
                        Icon(Icons.Default.Add, contentDescription = "New chat")
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Default.Forum, contentDescription = "Chat history")
                    }
                    Box {
                        IconButton(
                            onClick = { historyOpen = true },
                            enabled = state.recentPrompts.isNotEmpty(),
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Recent prompts")
                        }
                        DropdownMenu(
                            expanded = historyOpen,
                            onDismissRequest = { historyOpen = false },
                        ) {
                            state.recentPrompts.forEach { prompt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = prompt,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 280.dp),
                                        )
                                    },
                                    onClick = {
                                        draft = prompt
                                        historyOpen = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            ChatComposer(
                sending = state.sending,
                draft = draft,
                onDraftChange = { draft = it },
                onSend = {
                    val text = draft
                    draft = ""
                    viewModel.sendText(text)
                },
                onSendAudio = { viewModel.sendAudio(it) },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.messages.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 12.dp,
                        vertical = 8.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = state.messages, key = { it.id }) { msg ->
                        MessageBubble(
                            msg = msg,
                            audio = state.audio,
                            onToggleAudio = { viewModel.togglePlayback(msg) },
                            onSeekAudio = { pos -> viewModel.seekTo(msg.id, pos) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Consus AI",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            "Ask anything. Type a message or hold the mic to speak.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessageBubble(
    msg: Message,
    audio: AudioPlaybackState,
    onToggleAudio: () -> Unit,
    onSeekAudio: (Int) -> Unit,
) {
    val isUser = msg.role == Role.User
    val bubbleColor =
        if (isUser) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant
    val textColor =
        if (isUser) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (isUser && msg.audioPath != null) {
                    val isCurrent = audio.playingMessageId == msg.id
                    AudioPlayerRow(
                        isPlaying = isCurrent && audio.isPlaying,
                        positionMs = if (isCurrent) audio.positionMs else 0,
                        durationMs = if (isCurrent && audio.durationMs > 0) audio.durationMs else msg.audioDurationMs,
                        tint = textColor,
                        onToggle = onToggleAudio,
                        onSeek = onSeekAudio,
                    )
                } else if (isUser) {
                    Text(msg.content, color = textColor)
                } else if (msg.content.isEmpty() && msg.streaming) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = textColor,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(msg.phase ?: "Thinking…", color = textColor)
                    }
                } else {
                    MarkdownText(
                        markdown = msg.content + if (msg.streaming) " ▍" else "",
                        style = MaterialTheme.typography.bodyMedium.copy(color = textColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatComposer(
    sending: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onSendAudio: (java.io.File) -> Unit,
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

@Composable
private fun AudioPlayerRow(
    isPlaying: Boolean,
    positionMs: Int,
    durationMs: Int,
    tint: Color,
    onToggle: () -> Unit,
    onSeek: (Int) -> Unit,
) {
    val duration = durationMs.coerceAtLeast(0)
    val position = positionMs.coerceIn(0, duration)
    val progress = if (duration > 0) position.toFloat() / duration else 0f
    val display = if (isPlaying || position > 0) position else duration

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.width(220.dp),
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

@Composable
private fun HealthDot(status: HealthStatus, onClick: () -> Unit) {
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

package com.consus.chat.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.consus.chat.data.api.HealthStatus
import com.consus.chat.ui.theme.ConsusChatTheme
import java.io.File

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    ChatScreenContent(
        state = state,
        onOpenSettings = onOpenSettings,
        onOpenHistory = onOpenHistory,
        onNewChat = viewModel::newChat,
        onRefreshHealth = viewModel::refreshHealth,
        onSendText = viewModel::sendText,
        onSendAudio = viewModel::sendAudio,
        onTogglePlayback = viewModel::togglePlayback,
        onSeekAudio = viewModel::seekTo,
        onDismissError = viewModel::dismissError,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreenContent(
    state: ChatUiState,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onRefreshHealth: () -> Unit,
    onSendText: (String) -> Unit,
    onSendAudio: (File) -> Unit,
    onTogglePlayback: (Message) -> Unit,
    onSeekAudio: (String, Int) -> Unit,
    onDismissError: () -> Unit,
) {
    val listState = rememberLazyListState()
    val snackbarHost = remember { SnackbarHostState() }
    var draft by remember { mutableStateOf("") }
    var historyOpen by remember { mutableStateOf(false) }

    LaunchedEffect(
        state.messages.size,
        state.messages.lastOrNull()?.content?.length,
        state.messages.lastOrNull()?.uiBlocks?.size,
    ) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHost.showSnackbar(it)
            onDismissError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Consus Chat", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(10.dp))
                        HealthDot(status = state.health, onClick = onRefreshHealth)
                    }
                },
                actions = {
                    IconButton(onClick = onNewChat) {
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
                                            overflow = TextOverflow.Ellipsis,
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
                    onSendText(text)
                },
                onSendAudio = onSendAudio,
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items = state.messages, key = { it.id }) { msg ->
                        MessageBubble(
                            msg = msg,
                            audio = state.audio,
                            onToggleAudio = { onTogglePlayback(msg) },
                            onSeekAudio = { pos -> onSeekAudio(msg.id, pos) },
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720, name = "ChatScreen — conversation")
@Composable
private fun ChatScreenContentConversationPreview() {
    val state = ChatUiState(
        messages = listOf(
            Message(role = Role.User, content = "What's Charmander's number?"),
            Message(role = Role.Assistant, content = "Charmander is **#4** in the Pokédex."),
            Message(role = Role.User, content = "Cool, anything else?"),
            Message(role = Role.Assistant, content = "", streaming = true, phase = "Looking up moves…"),
        ),
        health = HealthStatus.Ok,
        sending = true,
        recentPrompts = listOf("Charmander details", "Bulbasaur details"),
    )
    ConsusChatTheme {
        ChatScreenContent(
            state = state,
            onOpenSettings = {},
            onOpenHistory = {},
            onNewChat = {},
            onRefreshHealth = {},
            onSendText = {},
            onSendAudio = {},
            onTogglePlayback = {},
            onSeekAudio = { _, _ -> },
            onDismissError = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720, name = "ChatScreen — empty")
@Composable
private fun ChatScreenContentEmptyPreview() {
    ConsusChatTheme {
        ChatScreenContent(
            state = ChatUiState(health = HealthStatus.Ok),
            onOpenSettings = {},
            onOpenHistory = {},
            onNewChat = {},
            onRefreshHealth = {},
            onSendText = {},
            onSendAudio = {},
            onTogglePlayback = {},
            onSeekAudio = { _, _ -> },
            onDismissError = {},
        )
    }
}

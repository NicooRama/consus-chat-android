package com.consus.chat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onDone: () -> Unit,
) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.baseUrl,
                onValueChange = { viewModel.update(it, state.apiKey) },
                label = { Text("Base URL") },
                placeholder = { Text("https://kaizenrecord.com/consus-ai/api") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.apiKey,
                onValueChange = { viewModel.update(state.baseUrl, it) },
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { viewModel.save(onDone) },
                enabled = state.baseUrl.isNotBlank() && state.apiKey.isNotBlank(),
            ) {
                Text("Save")
            }
            OutlinedButton(
                onClick = { viewModel.syncToWatch() },
                enabled = !state.syncing && state.baseUrl.isNotBlank() && state.apiKey.isNotBlank(),
            ) {
                Text(if (state.syncing) "Sending…" else "Send to watch")
            }
            state.watchSync?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "Defaults to https://kaizenrecord.com/consus-ai/api. For local dev on the Android emulator, use http://10.0.2.2:8000.",
            )
            Text(
                "Saving also pushes these values to the Consus watch app over the Wear Data Layer.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

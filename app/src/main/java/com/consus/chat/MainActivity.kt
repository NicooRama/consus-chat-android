package com.consus.chat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.consus.chat.ui.chat.ChatScreen
import com.consus.chat.ui.chat.ChatViewModel
import com.consus.chat.ui.history.ChatHistoryViewModel
import com.consus.chat.ui.history.HistoryListScreen
import com.consus.chat.ui.settings.SettingsScreen
import com.consus.chat.ui.settings.SettingsViewModel
import com.consus.chat.ui.theme.ConsusChatTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as ConsusApp
        val factory = AppViewModelFactory(app)
        setContent {
            ConsusChatTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppRoot(factory)
                }
            }
        }
    }
}

@Composable
private fun AppRoot(factory: ViewModelProvider.Factory) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "chat") {
        composable("chat") {
            val vm: ChatViewModel = viewModel(factory = factory)
            ChatScreen(
                viewModel = vm,
                onOpenSettings = { nav.navigate("settings") },
                onOpenHistory = { nav.navigate("history") },
            )
        }
        composable("settings") {
            val vm: SettingsViewModel = viewModel(factory = factory)
            SettingsScreen(
                viewModel = vm,
                onDone = { nav.popBackStack() },
            )
        }
        // Nested graph so the ChatHistoryViewModel is scoped to the history flow and
        // reset whenever the user leaves it.
        navigation(startDestination = "history/list", route = "history") {
            composable("history/list") { entry ->
                val parent = remember(entry) { nav.getBackStackEntry("history") }
                val vm: ChatHistoryViewModel = viewModel(parent, factory = factory)
                // Reuse the chat back-stack entry's ViewModel so resuming a session
                // mutates the same ChatViewModel instance the user returns to.
                val chatEntry = remember(entry) { nav.getBackStackEntry("chat") }
                val chatVm: ChatViewModel = viewModel(chatEntry, factory = factory)
                HistoryListScreen(
                    viewModel = vm,
                    onBack = { nav.popBackStack() },
                    onResume = { sessionId, messages ->
                        chatVm.resumeSession(sessionId, messages)
                        nav.popBackStack(route = "chat", inclusive = false)
                    },
                )
            }
        }
    }
}

class AppViewModelFactory(private val app: ConsusApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        ChatViewModel::class.java -> ChatViewModel(app.api, app.settings, app.promptHistory) as T
        SettingsViewModel::class.java -> SettingsViewModel(app.settings, app) as T
        ChatHistoryViewModel::class.java -> ChatHistoryViewModel(app.api) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}

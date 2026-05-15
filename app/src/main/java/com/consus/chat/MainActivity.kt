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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.consus.chat.ui.chat.ChatScreen
import com.consus.chat.ui.chat.ChatViewModel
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
            )
        }
        composable("settings") {
            val vm: SettingsViewModel = viewModel(factory = factory)
            SettingsScreen(
                viewModel = vm,
                onDone = { nav.popBackStack() },
            )
        }
    }
}

class AppViewModelFactory(private val app: ConsusApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        ChatViewModel::class.java -> ChatViewModel(app.api, app.settings, app.promptHistory) as T
        SettingsViewModel::class.java -> SettingsViewModel(app.settings) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}

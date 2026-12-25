package com.consus.chat.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.consus.chat.audio.AudioRecorder
import com.consus.chat.audio.SpeechTranscriber
import com.consus.chat.wear.speech.Speaker
import com.consus.chat.wear.sync.AudioTurnSender
import com.consus.chat.wear.ui.VoiceScreen
import com.consus.chat.wear.ui.WatchSettingsScreen
import com.consus.chat.wear.ui.theme.ConsusWatchTheme

class MainActivity : ComponentActivity() {

    private val vm: VoiceViewModel by viewModels {
        WearViewModelFactory(application as WearApp)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        keepScreenOnWhileBusy()

        setContent {
            ConsusWatchTheme {
                WearRoot(vm)
            }
        }
    }

    /**
     * A voice turn easily outlasts the watch screen timeout, and a screen that dies
     * mid-answer takes the TTS session with it — so the screen is pinned on while
     * anything is happening. Once idle, the pin is released after
     * [IDLE_SCREEN_TIMEOUT_MS] and the watch is free to sleep on its own schedule.
     */
    private fun keepScreenOnWhileBusy() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state
                    .map { it.stage }
                    .distinctUntilChanged()
                    // collectLatest: a new stage cancels a pending release, so the
                    // countdown only ever completes while genuinely idle.
                    .collectLatest { stage ->
                        if (stage != Stage.Idle) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            delay(IDLE_SCREEN_TIMEOUT_MS)
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app, or just raising your wrist, starts a turn on its own.
        vm.onAppForegrounded()
    }

    private companion object {
        const val IDLE_SCREEN_TIMEOUT_MS = 10_000L
    }
}

@Composable
private fun WearRoot(vm: VoiceViewModel) {
    val nav = rememberSwipeDismissableNavController()
    val context = LocalContext.current
    val state by vm.state.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> vm.onMicPermission(granted) }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        vm.onMicPermission(granted)
        if (!granted) permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    SwipeDismissableNavHost(navController = nav, startDestination = "voice") {
        composable("voice") {
            VoiceScreen(
                state = state,
                onMicTap = {
                    if (state.micGranted) {
                        vm.onMicTap()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onOpenSettings = {
                    // Auto-listen may have started a recording the moment the app opened;
                    // walking into settings clearly is not that turn.
                    vm.cancel()
                    nav.navigate("settings")
                },
            )
        }
        composable("settings") {
            WatchSettingsScreen(
                state = state,
                onSttMode = vm::setSttMode,
                onAutoStopOnSilence = vm::setAutoStopOnSilence,
                onResync = vm::resyncFromPhone,
                onNewSession = {
                    vm.newSession()
                    nav.popBackStack()
                },
            )
        }
    }
}

class WearViewModelFactory(private val app: WearApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        VoiceViewModel::class.java -> VoiceViewModel(
            api = app.api,
            audioTurns = AudioTurnSender(app, app.api),
            settings = app.settings,
            prefs = app.prefs,
            recorder = AudioRecorder(app),
            transcriber = SpeechTranscriber(app),
            speaker = Speaker(app),
            appContext = app,
        ) as T

        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}

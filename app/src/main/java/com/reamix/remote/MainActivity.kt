package com.reamix.remote

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reamix.remote.ui.connection.ConnectionSettingsScreen
import com.reamix.remote.ui.mixer.MixerScreen
import com.reamix.remote.ui.theme.ReaMixTheme
import com.reamix.remote.viewmodel.AppScreen
import com.reamix.remote.viewmodel.MixerViewModel

class MainActivity : ComponentActivity() {

    private val mixerViewModel: MixerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#111318")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#111318"))
        )

        setContent {
            ReaMixTheme {
                val uiState by mixerViewModel.uiState.collectAsStateWithLifecycle()
                val lifecycleOwner = LocalLifecycleOwner.current

                // Pause LAN polling when backgrounded, resume immediately when active
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> mixerViewModel.setAppForeground(true)
                            Lifecycle.Event.ON_PAUSE -> mixerViewModel.setAppForeground(false)
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                // Keep screen awake during mixing sessions if enabled in settings
                LaunchedEffect(uiState.settings.keepScreenOn) {
                    if (uiState.settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                when (uiState.currentScreen) {
                    AppScreen.MIXER -> {
                        MixerScreen(
                            uiState = uiState,
                            viewModel = mixerViewModel
                        )
                    }
                    AppScreen.CONNECTION_SETTINGS -> {
                        BackHandler {
                            mixerViewModel.openMixerScreen()
                        }
                        ConnectionSettingsScreen(
                            uiState = uiState,
                            viewModel = mixerViewModel
                        )
                    }
                }
            }
        }
    }
}

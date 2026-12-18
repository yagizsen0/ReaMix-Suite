package com.reamix.remote

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reamix.remote.ui.connection.ConnectionSettingsScreen
import com.reamix.remote.ui.mixer.MixerScreen
import com.reamix.remote.ui.theme.LocalImmersiveMode
import com.reamix.remote.ui.theme.ReaMixTheme
import com.reamix.remote.ui.theme.applyImmersiveMode
import com.reamix.remote.viewmodel.AppScreen
import com.reamix.remote.viewmodel.MixerViewModel
import com.reamix.remote.viewmodel.WorkspaceMode

class MainActivity : ComponentActivity() {

    private val mixerViewModel: MixerViewModel by viewModels()
    private var isImmersiveEnabled: Boolean = true

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        applyImmersiveMode(window, isImmersiveEnabled)

        setContent {
            val uiState by mixerViewModel.uiState.collectAsStateWithLifecycle()
            val immersive = uiState.settings.fullscreenImmersive
            val imeVisible = WindowInsets.isImeVisible
            val lifecycleOwner = LocalLifecycleOwner.current

            // Apply / toggle True Fullscreen Immersive Mode reactively
            LaunchedEffect(immersive) {
                isImmersiveEnabled = immersive
                applyImmersiveMode(window, immersive)
            }

            // Re-hide system bars cleanly once the soft keyboard closes
            LaunchedEffect(imeVisible, immersive) {
                if (!imeVisible && immersive) {
                    applyImmersiveMode(window, true)
                }
            }

            // Pause LAN polling when backgrounded, resume immediately when active
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            mixerViewModel.setAppForeground(true)
                            applyImmersiveMode(window, isImmersiveEnabled)
                        }
                        Lifecycle.Event.ON_PAUSE -> mixerViewModel.setAppForeground(false)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Keep screen awake during mixing sessions if enabled in settings, or automatically in Deck Mode
            val keepAwake = uiState.settings.keepScreenOn ||
                (uiState.currentScreen == AppScreen.MIXER &&
                    uiState.workspaceMode == WorkspaceMode.DECK &&
                    uiState.deckWakeLockEnabled)
            LaunchedEffect(keepAwake) {
                if (keepAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            CompositionLocalProvider(LocalImmersiveMode provides immersive) {
                ReaMixTheme {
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

    override fun onResume() {
        super.onResume()
        applyImmersiveMode(window, isImmersiveEnabled)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveMode(window, isImmersiveEnabled)
        }
    }
}

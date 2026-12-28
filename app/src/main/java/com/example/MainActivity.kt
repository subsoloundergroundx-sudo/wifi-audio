package com.example

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.ConnectionState
import com.example.ui.screens.MainScreen
import com.example.ui.screens.PairScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.WiFiAudioTheme
import com.example.viewmodel.AudioBridgeViewModel

object Routes {
    const val MAIN = "main"
    const val PAIR = "pair"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {

    private val viewModel: AudioBridgeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            WiFiAudioTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(uiState.settings.keepScreenOn, uiState.connectionState) {
                    if (uiState.settings.keepScreenOn && uiState.connectionState == ConnectionState.PAIRED) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                WiFiAudioApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun WiFiAudioApp(viewModel: AudioBridgeViewModel) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground),
        containerColor = ObsidianBackground,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.imePadding()
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceHigh,
                    contentColor = InkPrimary,
                    actionColor = ConnectedGreen
                )
            }
        }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.MAIN,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Routes.MAIN) {
                    MainScreen(
                        uiState = uiState,
                        onOpenPair = { navController.navigate(Routes.PAIR) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onClearSearch = viewModel::clearSearch,
                        onSubmitSearchOrUrl = viewModel::submitSearchOrUrl,
                        onPlayStream = viewModel::playStreamItem,
                        onAddToQueue = viewModel::addToQueue,
                        onRemoveFromQueue = viewModel::removeFromQueue,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onStop = viewModel::stopPlayback,
                        onNext = viewModel::nextTrack,
                        onPrevious = viewModel::previousTrack,
                        onSeek = viewModel::seekTo,
                        onVolumePreview = viewModel::setVolumePreview,
                        onVolumeCommit = viewModel::finishVolumeChange,
                        onVolumeStep = viewModel::stepVolume,
                        onToggleMute = viewModel::toggleMute,
                        onReconnect = viewModel::reconnect,
                        onMessage = viewModel::emitMessage
                    )
                }

                composable(Routes.PAIR) {
                    PairScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onRefreshWifi = viewModel::refreshWifiState,
                        onStartDiscovery = viewModel::startDiscovery,
                        onStopDiscovery = viewModel::stopDiscovery,
                        onSelectTv = viewModel::openPinDialog,
                        onPairByManualIp = viewModel::pairByManualIp,
                        onPinChange = viewModel::updatePinInput,
                        onPinSubmit = {
                            viewModel.submitPin {
                                navController.popBackStack(Routes.MAIN, inclusive = false)
                            }
                        },
                        onPinDismiss = viewModel::dismissPinDialog
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenPair = { navController.navigate(Routes.PAIR) },
                        onReconnect = viewModel::reconnect,
                        onUnpair = viewModel::unpair,
                        onUpdateDefaultPort = viewModel::updateDefaultPort,
                        onToggleAutoReconnect = viewModel::setAutoReconnect,
                        onToggleKeepScreenOn = viewModel::setKeepScreenOn,
                        onClearQueue = viewModel::clearQueueAndRecent
                    )
                }
            }
        }
    }
}

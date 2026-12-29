package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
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
import android.media.projection.MediaProjectionManager
import androidx.lifecycle.lifecycleScope
import com.example.audio.PhoneAudioCaptureService
import com.example.data.BridgePreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object Routes {
    const val MAIN = "main"
    const val PAIR = "pair"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {

    private val viewModel: AudioBridgeViewModel by viewModels()

    private var pendingHost: String? = null

    private val recordAudioLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) requestProjection()
        else viewModel.emitMessage("Microphone permission is needed to capture app audio.")
    }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            startCaptureService(result.resultCode, data)
        } else {
            viewModel.emitMessage("Audio capture was not allowed.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        if (savedInstanceState == null) startAudioCapture()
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

    /** Asks for microphone and screen-capture consent, then streams the phone's audio to the paired TV. */
    private fun startAudioCapture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            viewModel.emitMessage("Audio capture needs Android 10 or newer.")
            return
        }
        lifecycleScope.launch {
            val tv = BridgePreferences(applicationContext).pairedTvFlow.first()
            if (tv == null) {
                viewModel.emitMessage("Pair with a TV first to send audio.")
                return@launch
            }
            pendingHost = tv.host
            val granted = ContextCompat.checkSelfPermission(
                this@MainActivity, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) requestProjection() else recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestProjection() {
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    private fun startCaptureService(resultCode: Int, data: Intent) {
        val host = pendingHost ?: return
        PhoneAudioCaptureService.pendingProjectionData = data
        val intent = Intent(this, PhoneAudioCaptureService::class.java)
            .putExtra(PhoneAudioCaptureService.EXTRA_HOST, host)
            .putExtra(PhoneAudioCaptureService.EXTRA_RESULT_CODE, resultCode)
        ContextCompat.startForegroundService(this, intent)
        viewModel.emitMessage("Sending phone audio to the TV")
    }

    override fun onResume() {
        super.onResume()
        // Re-check Notification access and battery optimization status when returning from settings.
        viewModel.refreshActiveMedia()
        viewModel.refreshBatteryStatus()
    }
}

@Composable
private fun WiFiAudioApp(viewModel: AudioBridgeViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val postNotificationsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Transfer prompt banner remains visible in-app even if notifications are declined. */ }

    val openNotificationAccessSettings = {
        viewModel.markNotificationAccessPromptOpened()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPostPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPostPermission) {
                postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }.onFailure {
            viewModel.emitMessage("Unable to open Notification access settings.")
        }
        Unit
    }

    val requestUnrestrictedBattery = {
        viewModel.markBatteryPromptOpened()
        if (uiState.isBatteryUnrestricted) {
            viewModel.emitMessage(context.getString(R.string.battery_already_unrestricted))
        } else {
            val directIntent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            )
            runCatching {
                context.startActivity(directIntent)
            }.onFailure {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }.onFailure {
                    viewModel.emitMessage("Unable to open battery optimization settings.")
                }
            }
        }
        Unit
    }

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
                        onSendActiveSession = viewModel::sendActiveSessionToTv,
                        onToggleActiveSessionPlayback = viewModel::toggleActiveSessionPlayback,
                        onDismissTransferPrompt = viewModel::dismissTransferPrompt,
                        onDismissNotificationAccessDialog = viewModel::dismissNotificationAccessDialog,
                        onOpenNotificationAccessSettings = openNotificationAccessSettings,
                        onRefreshActiveMedia = viewModel::refreshActiveMedia,
                        onSetSleepTimerDuration = viewModel::setSleepTimerDuration,
                        onSetSleepTimerClockTime = viewModel::setSleepTimerClockTime,
                        onCancelSleepTimer = viewModel::cancelSleepTimer,
                        onTurnTvOffNow = viewModel::turnTvOffNow,
                        onRequestUnrestrictedBattery = requestUnrestrictedBattery,
                        onDismissBatteryDialog = viewModel::dismissBatteryDialog,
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
                        onSelectQualityMode = viewModel::setAudioQualityMode,
                        onOpenNotificationAccessSettings = openNotificationAccessSettings,
                        onRequestUnrestrictedBattery = requestUnrestrictedBattery,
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

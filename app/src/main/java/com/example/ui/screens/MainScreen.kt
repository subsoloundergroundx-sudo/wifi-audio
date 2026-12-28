package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ActiveMediaSession
import com.example.model.AudioQualityMode
import com.example.model.ConnectionState
import com.example.model.PlaybackState
import com.example.model.StreamItem
import com.example.model.TransferPromptState
import com.example.ui.components.MinimalAudioBars
import com.example.ui.components.SleepTimerSheetContent
import com.example.ui.components.StatusPill
import com.example.ui.components.formatShortDuration
import com.example.ui.components.formatTimerCountdown
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ConnectedGreenContainer
import com.example.ui.theme.DestructiveRed
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.viewmodel.BridgeUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: BridgeUiState,
    onOpenPair: () -> Unit,
    onOpenSettings: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSubmitSearchOrUrl: () -> Unit,
    onPlayStream: (StreamItem) -> Unit,
    onAddToQueue: (StreamItem) -> Unit,
    onRemoveFromQueue: (StreamItem) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumePreview: (Int) -> Unit,
    onVolumeCommit: () -> Unit,
    onVolumeStep: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onReconnect: () -> Unit,
    onSendActiveSession: (ActiveMediaSession) -> Unit,
    onToggleActiveSessionPlayback: (String) -> Unit,
    onDismissTransferPrompt: () -> Unit,
    onDismissNotificationAccessDialog: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onRefreshActiveMedia: () -> Unit,
    onSetSleepTimerDuration: (hours: Int, minutes: Int, startWhenPlaying: Boolean) -> String?,
    onSetSleepTimerClockTime: (hour24: Int, minute: Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onTurnTvOffNow: () -> Unit,
    onRequestUnrestrictedBattery: () -> Unit,
    onDismissBatteryDialog: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var showQueueSheet by remember { mutableStateOf(false) }
    var showActiveMediaSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }

    val isPaired = uiState.pairedTv != null
    val isConnected = uiState.connectionState == ConnectionState.PAIRED
    val isPlaying = uiState.status.playbackState == PlaybackState.PLAYING
    val isBuffering = uiState.status.playbackState == PlaybackState.BUFFERING

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: connection status pill + Queue & Settings buttons
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatusPill(
                        connectionState = uiState.connectionState,
                        tvName = uiState.pairedTv?.name,
                        onClick = {
                            if (uiState.connectionState == ConnectionState.UNREACHABLE) {
                                onReconnect()
                            } else {
                                onOpenPair()
                            }
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { showQueueSheet = true },
                            modifier = Modifier.testTag("queue_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = stringResource(R.string.action_queue),
                                tint = InkPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.action_settings),
                                tint = InkPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Transfer Prompt Banner when another media app starts playing while paired
                AnimatedVisibility(visible = uiState.transferPrompt != null) {
                    uiState.transferPrompt?.let { prompt ->
                        TransferPromptBanner(
                            prompt = prompt,
                            onSendToTv = { onSendActiveSession(prompt.session) },
                            onDismiss = onDismissTransferPrompt
                        )
                    }
                }

                // Inline Pair callout when not paired yet
                AnimatedVisibility(visible = !isPaired) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = SurfaceElevated,
                        border = BorderStroke(1.dp, OutlineSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.main_pair_banner_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.main_pair_banner_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary
                                )
                            }
                            Button(
                                onClick = onOpenPair,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ConnectedGreen,
                                    contentColor = ObsidianBackground
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pair_cta_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.action_pair),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                // Search or paste stream URL field
                StreamSearchBar(
                    query = uiState.searchQuery,
                    isDirectUrl = uiState.isDirectUrl,
                    onQueryChange = onSearchQueryChange,
                    onPasteClick = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = clipboard?.primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.coerceToText(context)
                            ?.toString()
                            ?.trim()
                        if (pasted.isNullOrBlank()) {
                            onMessage(context.getString(R.string.main_clipboard_empty))
                        } else {
                            onSearchQueryChange(pasted)
                        }
                    },
                    onClearClick = onClearSearch,
                    onSubmit = {
                        focusManager.clearFocus()
                        onSubmitSearchOrUrl()
                    }
                )

                // Direct URL confirmation strip or live Radio Browser search results
                AnimatedVisibility(visible = uiState.isDirectUrl) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                focusManager.clearFocus()
                                onSubmitSearchOrUrl()
                            }
                            .testTag("send_direct_url_card"),
                        shape = MaterialTheme.shapes.medium,
                        color = ConnectedGreenContainer,
                        border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                tint = ConnectedGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.main_url_detected),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ConnectedGreen
                                )
                                Text(
                                    text = uiState.searchQuery.trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = stringResource(R.string.action_play),
                                tint = ConnectedGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !uiState.isDirectUrl &&
                        (uiState.isSearchingStreams || uiState.searchResults.isNotEmpty() || uiState.searchError != null)
                ) {
                    SearchResultsPanel(
                        isLoading = uiState.isSearchingStreams,
                        results = uiState.searchResults,
                        errorMessage = uiState.searchError,
                        onPlay = { item ->
                            focusManager.clearFocus()
                            onPlayStream(item)
                            onClearSearch()
                        },
                        onAddToQueue = onAddToQueue
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Center Player Controls & Current Track
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Playback state label + small Audio Quality Mode label
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MinimalAudioBars(isPlaying = isPlaying && isConnected)
                        val stateLabel = when (uiState.status.playbackState) {
                            PlaybackState.PLAYING -> stringResource(R.string.main_state_playing)
                            PlaybackState.PAUSED -> stringResource(R.string.main_state_paused)
                            PlaybackState.BUFFERING -> stringResource(R.string.main_state_buffering)
                            PlaybackState.STOPPED -> stringResource(R.string.main_state_stopped)
                            PlaybackState.IDLE -> stringResource(R.string.main_state_idle)
                        }
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isPlaying && isConnected) ConnectedGreen else InkSecondary,
                                letterSpacing = 1.4.sp
                            )
                        )
                    }

                    // Small Audio Quality Mode & Sleep Timer labels
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val activeModeLabel = when (uiState.settings.audioQualityMode) {
                            AudioQualityMode.LOW_LATENCY -> stringResource(R.string.quality_label_low_latency)
                            AudioQualityMode.LOSSLESS -> stringResource(R.string.quality_label_lossless)
                        }
                        val qualityBadgeText = uiState.status.latencyMs?.let { ms ->
                            stringResource(R.string.quality_latency_format, activeModeLabel, ms)
                        } ?: activeModeLabel
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onOpenSettings)
                                .testTag("audio_quality_label"),
                            shape = RoundedCornerShape(50),
                            color = SurfaceElevated,
                            border = BorderStroke(1.dp, OutlineSubtle)
                        ) {
                            Text(
                                text = qualityBadgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (uiState.settings.audioQualityMode == AudioQualityMode.LOSSLESS) {
                                        ConnectedGreen
                                    } else {
                                        InkSecondary
                                    },
                                    fontSize = 10.sp,
                                    letterSpacing = 1.0.sp
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        val timer = uiState.sleepTimer
                        val timerText = when {
                            timer.isRunning -> stringResource(
                                R.string.sleep_timer_chip_countdown_format,
                                formatTimerCountdown(timer.remainingSeconds)
                            )
                            timer.isArmedWaitingForPlay && timer.armedDurationSeconds != null -> stringResource(
                                R.string.sleep_timer_chip_armed_format,
                                formatShortDuration(timer.armedDurationSeconds)
                            )
                            else -> stringResource(R.string.sleep_timer_chip_idle)
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { showSleepTimerSheet = true }
                                .testTag("sleep_timer_chip"),
                            shape = RoundedCornerShape(50),
                            color = when {
                                timer.isRunning -> ConnectedGreenContainer
                                timer.isArmedWaitingForPlay -> WarningAmberContainer
                                else -> SurfaceElevated
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    timer.isRunning -> ConnectedGreen.copy(alpha = 0.5f)
                                    timer.isArmedWaitingForPlay -> WarningAmber.copy(alpha = 0.5f)
                                    else -> OutlineSubtle
                                }
                            )
                        ) {
                            Text(
                                text = timerText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = when {
                                        timer.isRunning -> ConnectedGreen
                                        timer.isArmedWaitingForPlay -> WarningAmber
                                        else -> InkSecondary
                                    },
                                    fontSize = 10.sp,
                                    letterSpacing = 1.0.sp
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Track title & subtitle
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val track = uiState.status.track
                    Text(
                        text = track.title.ifBlank { stringResource(R.string.main_no_track_title) },
                        style = MaterialTheme.typography.headlineLarge,
                        color = if (track.hasTrack) InkPrimary else InkSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("current_track_title")
                    )
                    Text(
                        text = when {
                            track.artist.isNotBlank() -> track.artist
                            isPaired -> stringResource(R.string.main_no_track_subtitle_paired)
                            else -> stringResource(R.string.main_no_track_subtitle_unpaired)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = InkSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("current_track_artist")
                    )
                }

                // Playback progress bar or LIVE indicator
                PlaybackProgressSection(
                    positionMs = uiState.status.track.positionMs,
                    durationMs = uiState.status.track.durationMs,
                    isLive = uiState.status.track.hasTrack && uiState.status.track.isLive,
                    isEnabled = isPaired && uiState.status.track.durationMs > 0L,
                    onSeek = onSeek
                )

                // Large high-contrast transport controls: Previous, Play/Pause, Stop, Next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TransportSecondaryButton(
                        icon = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.action_previous),
                        enabled = isPaired,
                        testTag = "previous_button",
                        onClick = onPrevious
                    )

                    Surface(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onTogglePlayPause)
                            .testTag("play_pause_button"),
                        shape = CircleShape,
                        color = if (isPaired) InkPrimary else SurfaceHigh,
                        border = if (isPaired) null else BorderStroke(1.dp, OutlineStrong)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(30.dp),
                                    color = if (isPaired) ObsidianBackground else InkSecondary,
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(
                                        if (isPlaying) R.string.action_pause else R.string.action_play
                                    ),
                                    tint = if (isPaired) ObsidianBackground else InkSecondary,
                                    modifier = Modifier.size(42.dp)
                                )
                            }
                        }
                    }

                    TransportSecondaryButton(
                        icon = Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.action_stop),
                        enabled = isPaired,
                        testTag = "stop_button",
                        onClick = onStop
                    )

                    TransportSecondaryButton(
                        icon = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.action_next),
                        enabled = isPaired,
                        testTag = "next_button",
                        onClick = onNext
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Bottom controls: Volume card + compact Active Media row
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                VolumeControlCard(
                    volume = uiState.status.volume,
                    isMuted = uiState.status.isMuted,
                    isPaired = isPaired,
                    onVolumePreview = onVolumePreview,
                    onVolumeCommit = onVolumeCommit,
                    onStep = onVolumeStep,
                    onToggleMute = onToggleMute
                )

                val playingCount = uiState.activeSessions.count { it.isPlaying }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(MaterialTheme.shapes.large)
                        .clickable {
                            onRefreshActiveMedia()
                            showActiveMediaSheet = true
                        }
                        .testTag("active_media_button"),
                    shape = MaterialTheme.shapes.large,
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, OutlineSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = if (playingCount > 0) ConnectedGreen else InkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.media_sessions_button),
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = when {
                                    !uiState.hasNotificationAccess -> stringResource(R.string.media_access_grant)
                                    playingCount > 0 -> stringResource(R.string.media_sessions_count_format, playingCount)
                                    else -> stringResource(R.string.media_sessions_total_format, uiState.activeSessions.size)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    !uiState.hasNotificationAccess -> InkSecondary
                                    playingCount > 0 -> ConnectedGreen
                                    else -> InkSecondary
                                }
                            )
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceElevated,
            contentColor = InkPrimary
        ) {
            QueueSheetContent(
                items = uiState.queue,
                currentUrl = uiState.status.track.url,
                onPlay = { item ->
                    showQueueSheet = false
                    onPlayStream(item)
                },
                onRemove = onRemoveFromQueue
            )
        }
    }

    if (showActiveMediaSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showActiveMediaSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceElevated,
            contentColor = InkPrimary
        ) {
            ActiveMediaSheetContent(
                hasAccess = uiState.hasNotificationAccess,
                sessions = uiState.activeSessions,
                onGrantAccess = {
                    showActiveMediaSheet = false
                    onOpenNotificationAccessSettings()
                },
                onTogglePlayback = onToggleActiveSessionPlayback,
                onSendToTv = { session ->
                    showActiveMediaSheet = false
                    onSendActiveSession(session)
                }
            )
        }
    }

    if (uiState.showNotificationAccessDialog) {
        AlertDialog(
            onDismissRequest = onDismissNotificationAccessDialog,
            containerColor = SurfaceElevated,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = {
                Text(
                    text = stringResource(R.string.media_access_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.media_access_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = onOpenNotificationAccessSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ConnectedGreen,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("grant_notification_access_button")
                ) {
                    Text(stringResource(R.string.media_access_grant))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissNotificationAccessDialog,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.media_access_later), color = InkSecondary)
                }
            }
        )
    }

    if (showSleepTimerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSleepTimerSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceElevated,
            contentColor = InkPrimary
        ) {
            SleepTimerSheetContent(
                timerState = uiState.sleepTimer,
                tvName = uiState.pairedTv?.name,
                onSetDuration = onSetSleepTimerDuration,
                onSetClockTime = onSetSleepTimerClockTime,
                onCancelTimer = onCancelSleepTimer,
                onTurnTvOffNow = onTurnTvOffNow,
                onClose = { showSleepTimerSheet = false }
            )
        }
    }

    if (uiState.showBatteryDialog) {
        AlertDialog(
            onDismissRequest = onDismissBatteryDialog,
            containerColor = SurfaceElevated,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = {
                Text(
                    text = stringResource(R.string.battery_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.battery_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = onRequestUnrestrictedBattery,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ConnectedGreen,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("grant_battery_unrestricted_button")
                ) {
                    Text(stringResource(R.string.battery_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissBatteryDialog,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.battery_dialog_later), color = InkSecondary)
                }
            }
        )
    }
}

@Composable
private fun TransferPromptBanner(
    prompt: TransferPromptState,
    onSendToTv: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfer_prompt_banner"),
        shape = MaterialTheme.shapes.large,
        color = ConnectedGreenContainer,
        border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Cast,
                    contentDescription = null,
                    tint = ConnectedGreen,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(
                            R.string.media_transfer_prompt_format,
                            prompt.session.appName,
                            prompt.tvName
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                    if (prompt.session.trackTitle.isNotBlank()) {
                        val subtitle = listOf(prompt.session.trackTitle, prompt.session.artist)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("transfer_dismiss_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, OutlineStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
                ) {
                    Text(stringResource(R.string.media_dismiss))
                }
                Button(
                    onClick = onSendToTv,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("transfer_send_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ConnectedGreen,
                        contentColor = ObsidianBackground
                    )
                ) {
                    Text(stringResource(R.string.media_send_to_tv))
                }
            }
        }
    }
}

@Composable
private fun ActiveMediaSheetContent(
    hasAccess: Boolean,
    sessions: List<ActiveMediaSession>,
    onGrantAccess: () -> Unit,
    onTogglePlayback: (String) -> Unit,
    onSendToTv: (ActiveMediaSession) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = stringResource(R.string.media_section_title),
            style = MaterialTheme.typography.titleLarge,
            color = InkPrimary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        )
        HorizontalDivider(color = OutlineSubtle)

        if (!hasAccess) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.media_access_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onGrantAccess,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ConnectedGreen,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                ) {
                    Text(stringResource(R.string.media_access_grant))
                }
            }
        } else if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.media_sessions_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items = sessions, key = { it.sessionKey }) { session ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = SurfaceHigh,
                        border = BorderStroke(
                            1.dp,
                            if (session.isPlaying) ConnectedGreen.copy(alpha = 0.4f) else OutlineSubtle
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = session.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (session.isPlaying) ConnectedGreenContainer else SurfaceElevated,
                                        border = BorderStroke(
                                            1.dp,
                                            if (session.isPlaying) ConnectedGreen.copy(alpha = 0.5f) else OutlineSubtle
                                        )
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (session.isPlaying) R.string.media_state_playing
                                                else R.string.media_state_paused
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (session.isPlaying) ConnectedGreen else InkSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onTogglePlayback(session.sessionKey) },
                                        modifier = Modifier.testTag("session_play_pause_button")
                                    ) {
                                        Icon(
                                            imageVector = if (session.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = stringResource(
                                                if (session.isPlaying) R.string.action_pause else R.string.action_play
                                            ),
                                            tint = InkPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = session.trackTitle.ifBlank { stringResource(R.string.media_unknown_track) },
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (session.artist.isNotBlank()) {
                                    Text(
                                        text = session.artist,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Only PLAYING sessions are candidates for transfer.
                            if (session.isTransferCandidate) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (session.hasStreamUrl) {
                                            formatTime(session.positionSeconds * 1000L)
                                        } else {
                                            stringResource(R.string.media_no_url_available)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkMuted,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Button(
                                        onClick = { onSendToTv(session) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (session.hasStreamUrl) ConnectedGreen else SurfaceElevated,
                                            contentColor = if (session.hasStreamUrl) ObsidianBackground else InkPrimary
                                        ),
                                        border = if (session.hasStreamUrl) null else BorderStroke(1.dp, OutlineStrong),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("session_send_to_tv_button")
                                    ) {
                                        Text(stringResource(R.string.media_send_to_tv))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamSearchBar(
    query: String,
    isDirectUrl: Boolean,
    onQueryChange: (String) -> Unit,
    onPasteClick: () -> Unit,
    onClearClick: () -> Unit,
    onSubmit: () -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("stream_search_input"),
        placeholder = {
            Text(
                text = stringResource(R.string.main_search_placeholder),
                style = MaterialTheme.typography.bodyLarge,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = if (isDirectUrl) Icons.Filled.Link else Icons.Filled.Search,
                contentDescription = null,
                tint = if (isDirectUrl) ConnectedGreen else InkSecondary,
                modifier = Modifier.size(22.dp)
            )
        },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = onClearClick,
                        modifier = Modifier.testTag("clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = InkSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onPasteClick,
                        modifier = Modifier.testTag("paste_url_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = stringResource(R.string.action_paste),
                            tint = InkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = InkPrimary),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = if (isDirectUrl) ImeAction.Send else ImeAction.Search
        ),
        keyboardActions = KeyboardActions(
            onSend = { onSubmit() },
            onSearch = { onSubmit() },
            onDone = { onSubmit() }
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SurfaceElevated,
            unfocusedContainerColor = SurfaceElevated,
            focusedBorderColor = if (isDirectUrl) ConnectedGreen else InkPrimary,
            unfocusedBorderColor = OutlineSubtle,
            cursorColor = ConnectedGreen
        )
    )
}

@Composable
private fun SearchResultsPanel(
    isLoading: Boolean,
    results: List<StreamItem>,
    errorMessage: String?,
    onPlay: (StreamItem) -> Unit,
    onAddToQueue: (StreamItem) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = SurfaceElevated,
        border = BorderStroke(1.dp, OutlineSubtle)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            when {
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = ConnectedGreen,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.main_searching_streams),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                }
                errorMessage != null -> {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DestructiveRed,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                results.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.main_no_search_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                else -> {
                    results.take(5).forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlay(item) }
                                .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                .heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radio,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onAddToQueue(item) }) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.action_queue),
                                    tint = InkPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        if (index < results.take(5).lastIndex) {
                            HorizontalDivider(
                                color = OutlineSubtle,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackProgressSection(
    positionMs: Long,
    durationMs: Long,
    isLive: Boolean,
    isEnabled: Boolean,
    onSeek: (Long) -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (durationMs > 0L) {
            val fraction = if (dragging) dragFraction else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            Slider(
                value = fraction,
                onValueChange = {
                    dragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    dragging = false
                    onSeek((dragFraction * durationMs).toLong())
                },
                enabled = isEnabled,
                colors = SliderDefaults.colors(
                    thumbColor = InkPrimary,
                    activeTrackColor = InkPrimary,
                    inactiveTrackColor = OutlineSubtle,
                    disabledThumbColor = InkMuted,
                    disabledActiveTrackColor = OutlineStrong,
                    disabledInactiveTrackColor = OutlineSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("playback_progress_slider")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime((fraction * durationMs).toLong()),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                Text(
                    text = formatTime(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 12.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isLive) ConnectedGreen.copy(alpha = 0.65f) else OutlineSubtle)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isLive) stringResource(R.string.main_label_live) else "--:--",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLive) ConnectedGreen else InkMuted
                )
                Text(
                    text = if (isLive) stringResource(R.string.main_label_live) else "--:--",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }
        }
    }
}

@Composable
private fun TransportSecondaryButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = SurfaceElevated,
        border = BorderStroke(1.dp, if (enabled) OutlineStrong else OutlineSubtle)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) InkPrimary else InkMuted,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun VolumeControlCard(
    volume: Int,
    isMuted: Boolean,
    isPaired: Boolean,
    onVolumePreview: (Int) -> Unit,
    onVolumeCommit: () -> Unit,
    onStep: (Int) -> Unit,
    onToggleMute: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = SurfaceElevated,
        border = BorderStroke(1.dp, OutlineSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.testTag("mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted || volume == 0) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = stringResource(
                                if (isMuted) R.string.action_unmute else R.string.action_mute
                            ),
                            tint = if (isMuted) DestructiveRed else InkPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.action_volume),
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                }
                Text(
                    text = if (isMuted) "0%" else "$volume%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = if (isPaired && !isMuted) ConnectedGreen else InkSecondary
                    ),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .testTag("volume_percentage")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { onStep(-5) },
                    modifier = Modifier.testTag("volume_down_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = stringResource(R.string.action_volume_down),
                        tint = InkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Slider(
                    value = (if (isMuted) 0 else volume).toFloat(),
                    onValueChange = { onVolumePreview(it.toInt()) },
                    onValueChangeFinished = onVolumeCommit,
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = InkPrimary,
                        activeTrackColor = if (isMuted) OutlineStrong else ConnectedGreen,
                        inactiveTrackColor = SurfaceHigh
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("volume_slider")
                )
                IconButton(
                    onClick = { onStep(5) },
                    modifier = Modifier.testTag("volume_up_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.action_volume_up),
                        tint = InkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueSheetContent(
    items: List<StreamItem>,
    currentUrl: String,
    onPlay: (StreamItem) -> Unit,
    onRemove: (StreamItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = stringResource(R.string.main_queue_title),
            style = MaterialTheme.typography.titleLarge,
            color = InkPrimary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        )
        HorizontalDivider(color = OutlineSubtle)

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.main_queue_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(items = items, key = { it.url }) { item ->
                    val active = item.url == currentUrl
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlay(item) }
                            .padding(start = 24.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
                            .heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (active) Icons.Filled.PlayArrow else Icons.Filled.Radio,
                            contentDescription = null,
                            tint = if (active) ConnectedGreen else InkSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (active) ConnectedGreen else InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onRemove(item) }) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.action_remove),
                                tint = InkSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

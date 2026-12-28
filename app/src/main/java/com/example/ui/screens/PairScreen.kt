package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.DiscoveredTv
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
import com.example.viewmodel.PinDialogState

@Composable
fun PairScreen(
    uiState: BridgeUiState,
    onBack: () -> Unit,
    onRefreshWifi: () -> Unit,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onSelectTv: (DiscoveredTv) -> Unit,
    onPairByManualIp: (host: String, port: String) -> String?,
    onPinChange: (String) -> Unit,
    onPinSubmit: () -> Unit,
    onPinDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showManualDialog by remember { mutableStateOf(false) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    val nearbyWifiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionNotice = null
            onStartDiscovery()
        } else {
            permissionNotice = "Wi-Fi discovery permission denied. You can still use Pair by IP."
        }
    }

    val startSearchWithPermission = {
        onRefreshWifi()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                permissionNotice = null
                onStartDiscovery()
            } else {
                nearbyWifiPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        } else {
            permissionNotice = null
            onStartDiscovery()
        }
    }

    LaunchedEffect(Unit) {
        onRefreshWifi()
    }

    DisposableEffect(Unit) {
        onDispose { onStopDiscovery() }
    }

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
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        onStopDiscovery()
                        onBack()
                    },
                    modifier = Modifier.testTag("pair_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = InkPrimary
                    )
                }
                Text(
                    text = stringResource(R.string.pair_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.pair_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = InkSecondary
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Primary Pair (start/stop mDNS search) button
            Button(
                onClick = {
                    if (uiState.isDiscovering) {
                        onStopDiscovery()
                    } else {
                        startSearchWithPermission()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("pair_search_button"),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.isDiscovering) SurfaceHigh else ConnectedGreen,
                    contentColor = if (uiState.isDiscovering) InkPrimary else ObsidianBackground
                ),
                border = if (uiState.isDiscovering) BorderStroke(1.dp, OutlineStrong) else null
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (uiState.isDiscovering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = ConnectedGreen,
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = stringResource(R.string.action_stop_search),
                            style = MaterialTheme.typography.titleMedium
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Wifi,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.action_pair),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Secondary Pair by IP button
            OutlinedButton(
                onClick = { showManualDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("pair_by_ip_button"),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, OutlineStrong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lan,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_pair_by_ip),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Wi-Fi offline warning or error notices
            AnimatedVisibility(visible = !uiState.isWifiConnected) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = WarningAmberContainer,
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.pair_wifi_warning),
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarningAmber
                        )
                    }
                }
            }

            val errorNotice = permissionNotice ?: uiState.discoveryError
            AnimatedVisibility(visible = errorNotice != null) {
                Text(
                    text = errorNotice.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DestructiveRed,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            AnimatedVisibility(visible = uiState.isDiscovering) {
                Text(
                    text = stringResource(R.string.pair_searching),
                    style = MaterialTheme.typography.labelSmall.copy(color = ConnectedGreen),
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            Text(
                text = stringResource(R.string.pair_discovered_header),
                style = MaterialTheme.typography.labelLarge,
                color = InkSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
            )

            if (uiState.discoveredTvs.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, OutlineSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tv,
                            contentDescription = null,
                            tint = InkMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.pair_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.pair_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(
                        items = uiState.discoveredTvs,
                        key = { "${it.serviceName}:${it.host}:${it.port}" }
                    ) { tv ->
                        DiscoveredTvCard(
                            tv = tv,
                            onClick = { onSelectTv(tv) }
                        )
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        ManualIpDialog(
            defaultPort = uiState.settings.defaultPort,
            onDismiss = { showManualDialog = false },
            onSubmit = { host, port ->
                val error = onPairByManualIp(host, port)
                if (error == null) {
                    showManualDialog = false
                }
                error
            }
        )
    }

    uiState.pinDialog?.let { pinState ->
        PinEntryDialog(
            state = pinState,
            onPinChange = onPinChange,
            onSubmit = onPinSubmit,
            onDismiss = onPinDismiss
        )
    }
}

@Composable
private fun DiscoveredTvCard(
    tv: DiscoveredTv,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("discovered_tv_card_${tv.host}"),
        shape = MaterialTheme.shapes.large,
        color = SurfaceElevated,
        border = BorderStroke(1.dp, OutlineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(ConnectedGreenContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Tv,
                    contentDescription = null,
                    tint = ConnectedGreen,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = tv.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tv.addressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.pair_tap_to_pair),
                style = MaterialTheme.typography.labelMedium,
                color = ConnectedGreen
            )
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = InkSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ManualIpDialog(
    defaultPort: Int,
    onDismiss: () -> Unit,
    onSubmit: (host: String, port: String) -> String?
) {
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf(defaultPort.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        titleContentColor = InkPrimary,
        textContentColor = InkSecondary,
        title = {
            Text(
                text = stringResource(R.string.pair_manual_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.pair_manual_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = {
                        host = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.pair_ip_label)) },
                    placeholder = { Text(stringResource(R.string.pair_ip_placeholder)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = InkPrimary
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ConnectedGreen,
                        unfocusedBorderColor = OutlineStrong,
                        cursorColor = ConnectedGreen,
                        focusedLabelColor = ConnectedGreen,
                        unfocusedLabelColor = InkSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_ip_input")
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = {
                        port = it.filter { ch -> ch.isDigit() }.take(5)
                        error = null
                    },
                    label = { Text(stringResource(R.string.pair_port_label)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = InkPrimary
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { error = onSubmit(host, port) }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ConnectedGreen,
                        unfocusedBorderColor = OutlineStrong,
                        cursorColor = ConnectedGreen,
                        focusedLabelColor = ConnectedGreen,
                        unfocusedLabelColor = InkSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_port_input")
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DestructiveRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { error = onSubmit(host, port) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ConnectedGreen,
                    contentColor = ObsidianBackground
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("manual_ip_confirm_button")
            ) {
                Text(stringResource(R.string.action_connect))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), color = InkSecondary)
            }
        }
    )
}

@Composable
private fun PinEntryDialog(
    state: PinDialogState,
    onPinChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        titleContentColor = InkPrimary,
        textContentColor = InkSecondary,
        title = {
            Text(
                text = stringResource(R.string.pair_pin_title_format),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.pair_pin_subtitle_format, state.targetTv.name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )

                // Large high-contrast 4-digit PIN cells
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    repeat(4) { index ->
                        val digit = state.pinInput.getOrNull(index)?.toString() ?: ""
                        val focused = state.pinInput.length == index
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(SurfaceHigh, RoundedCornerShape(12.dp))
                                .border(
                                    width = if (focused) 2.dp else 1.dp,
                                    color = when {
                                        state.errorMessage != null -> DestructiveRed
                                        focused -> ConnectedGreen
                                        digit.isNotEmpty() -> InkPrimary
                                        else -> OutlineStrong
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = digit,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 26.sp,
                                    color = InkPrimary
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.pinInput,
                    onValueChange = onPinChange,
                    label = { Text(stringResource(R.string.pair_pin_label)) },
                    singleLine = true,
                    enabled = !state.isSubmitting,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = InkPrimary,
                        letterSpacing = 6.sp
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ConnectedGreen,
                        unfocusedBorderColor = OutlineStrong,
                        cursorColor = ConnectedGreen,
                        focusedLabelColor = ConnectedGreen,
                        unfocusedLabelColor = InkSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_input")
                )

                if (state.isSubmitting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ConnectedGreen,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.pair_pin_verifying),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ConnectedGreen
                        )
                    }
                }

                state.errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DestructiveRed,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !state.isSubmitting && state.pinInput.length == 4,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ConnectedGreen,
                    contentColor = ObsidianBackground,
                    disabledContainerColor = SurfaceHigh,
                    disabledContentColor = InkMuted
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pin_submit_button")
            ) {
                Text(stringResource(R.string.action_pair))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.isSubmitting,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), color = InkSecondary)
            }
        }
    )
}

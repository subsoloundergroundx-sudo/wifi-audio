package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioQualityMode
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ConnectedGreenContainer
import com.example.ui.theme.DestructiveRed
import com.example.ui.theme.DestructiveRedContainer
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import com.example.viewmodel.BridgeUiState

@Composable
fun SettingsScreen(
    uiState: BridgeUiState,
    onBack: () -> Unit,
    onOpenPair: () -> Unit,
    onReconnect: () -> Unit,
    onUnpair: () -> Unit,
    onSelectQualityMode: (AudioQualityMode) -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onRequestUnrestrictedBattery: () -> Unit,
    onUpdateDefaultPort: (String) -> Boolean,
    onToggleAutoReconnect: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onClearQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showUnpairDialog by remember { mutableStateOf(false) }
    var showPortDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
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
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = InkPrimary
                    )
                }
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary
                )
            }

            // Paired Receiver section
            SettingsSection(title = stringResource(R.string.settings_section_receiver)) {
                val tv = uiState.pairedTv
                if (tv != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(ConnectedGreenContainer, MaterialTheme.shapes.medium),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tv,
                                    contentDescription = null,
                                    tint = ConnectedGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tv.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = tv.addressLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onReconnect,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("reconnect_button"),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, OutlineStrong),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.action_reconnect))
                            }

                            Button(
                                onClick = { showUnpairDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("unpair_button"),
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DestructiveRedContainer,
                                    contentColor = DestructiveRed
                                ),
                                border = BorderStroke(1.dp, DestructiveRed.copy(alpha = 0.45f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LinkOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.action_unpair))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.status_not_paired),
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_not_paired_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                        Button(
                            onClick = onOpenPair,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ConnectedGreen,
                                contentColor = ObsidianBackground
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_pair_button")
                        ) {
                            Text(stringResource(R.string.action_pair))
                        }
                    }
                }
            }

            // Audio Quality Mode section (Low Latency vs Lossless)
            SettingsSection(title = stringResource(R.string.quality_section_title)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    QualityModeRow(
                        title = stringResource(R.string.quality_low_latency),
                        description = stringResource(R.string.quality_low_latency_desc),
                        selected = uiState.settings.audioQualityMode == AudioQualityMode.LOW_LATENCY,
                        testTag = "quality_low_latency_option",
                        onClick = { onSelectQualityMode(AudioQualityMode.LOW_LATENCY) }
                    )
                    HorizontalDivider(
                        color = OutlineSubtle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    QualityModeRow(
                        title = stringResource(R.string.quality_lossless),
                        description = stringResource(R.string.quality_lossless_desc),
                        selected = uiState.settings.audioQualityMode == AudioQualityMode.LOSSLESS,
                        testTag = "quality_lossless_option",
                        onClick = { onSelectQualityMode(AudioQualityMode.LOSSLESS) }
                    )

                    uiState.status.reportedQuality?.let { tvQuality ->
                        HorizontalDivider(
                            color = OutlineSubtle,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        val reportedText = uiState.status.latencyMs?.let { ms ->
                            stringResource(R.string.quality_latency_format, tvQuality.label, ms)
                        } ?: tvQuality.label
                        Text(
                            text = stringResource(R.string.quality_tv_reported_format, reportedText),
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectedGreen,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            // Active Media Detection / Notification access section
            SettingsSection(title = stringResource(R.string.media_section_title)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenNotificationAccessSettings)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .heightIn(min = 52.dp)
                        .testTag("notification_access_row"),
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
                            text = stringResource(R.string.media_access_row_title),
                            style = MaterialTheme.typography.bodyLarge,
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(
                                if (uiState.hasNotificationAccess) R.string.media_access_row_granted
                                else R.string.media_access_row_missing
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.hasNotificationAccess) ConnectedGreen else InkSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Battery & Background section (unrestricted battery option)
            SettingsSection(title = stringResource(R.string.battery_section_title)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRequestUnrestrictedBattery)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .heightIn(min = 52.dp)
                        .testTag("battery_usage_row"),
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
                            text = stringResource(R.string.battery_row_title),
                            style = MaterialTheme.typography.bodyLarge,
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(
                                if (uiState.isBatteryUnrestricted) R.string.battery_status_unrestricted
                                else R.string.battery_status_restricted
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.isBatteryUnrestricted) ConnectedGreen else InkSecondary
                        )
                    }
                    if (!uiState.isBatteryUnrestricted) {
                        Text(
                            text = stringResource(R.string.battery_action_allow),
                            style = MaterialTheme.typography.labelLarge,
                            color = ConnectedGreen
                        )
                    }
                }
            }

            // Audio Routing disclosure card
            SettingsSection(title = stringResource(R.string.settings_section_routing)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsOff,
                        contentDescription = null,
                        tint = ConnectedGreen,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(22.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.settings_routing_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_routing_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                }
            }

            // Preferences section
            SettingsSection(title = stringResource(R.string.settings_section_preferences)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_auto_reconnect),
                        description = stringResource(R.string.settings_auto_reconnect_desc),
                        checked = uiState.settings.autoReconnect,
                        testTag = "auto_reconnect_switch",
                        onCheckedChange = onToggleAutoReconnect
                    )
                    HorizontalDivider(
                        color = OutlineSubtle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_keep_screen_on),
                        description = stringResource(R.string.settings_keep_screen_on_desc),
                        checked = uiState.settings.keepScreenOn,
                        testTag = "keep_screen_on_switch",
                        onCheckedChange = onToggleKeepScreenOn
                    )
                    HorizontalDivider(
                        color = OutlineSubtle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPortDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .heightIn(min = 48.dp)
                            .testTag("default_port_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_default_port),
                            style = MaterialTheme.typography.bodyLarge,
                            color = InkPrimary
                        )
                        Text(
                            text = uiState.settings.defaultPort.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectedGreen
                        )
                    }
                    HorizontalDivider(
                        color = OutlineSubtle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onClearQueue)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .heightIn(min = 48.dp)
                            .testTag("clear_recent_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_clear_recent),
                                style = MaterialTheme.typography.bodyLarge,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_clear_recent_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Protocol Info section
            SettingsSection(title = stringResource(R.string.settings_section_about)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsKeyValueRow(
                        label = stringResource(R.string.settings_service_type),
                        value = stringResource(R.string.settings_service_type_value)
                    )
                    HorizontalDivider(
                        color = OutlineSubtle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    SettingsKeyValueRow(
                        label = stringResource(R.string.sleep_timer_protocol_label),
                        value = stringResource(R.string.sleep_timer_protocol_value)
                    )
                    HorizontalDivider(
                        color = OutlineSubtle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    SettingsKeyValueRow(
                        label = stringResource(R.string.settings_app_version),
                        value = stringResource(R.string.settings_app_version_value)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showUnpairDialog && uiState.pairedTv != null) {
        AlertDialog(
            onDismissRequest = { showUnpairDialog = false },
            containerColor = SurfaceElevated,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = {
                Text(stringResource(R.string.settings_unpair_dialog_title))
            },
            text = {
                Text(stringResource(R.string.settings_unpair_dialog_body, uiState.pairedTv.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnpairDialog = false
                        onUnpair()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DestructiveRed,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_unpair_button")
                ) {
                    Text(stringResource(R.string.action_unpair))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUnpairDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), color = InkSecondary)
                }
            }
        )
    }

    if (showPortDialog) {
        var portText by remember { mutableStateOf(uiState.settings.defaultPort.toString()) }
        var isInvalid by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showPortDialog = false },
            containerColor = SurfaceElevated,
            titleContentColor = InkPrimary,
            title = { Text(stringResource(R.string.settings_default_port)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = {
                            portText = it.filter { ch -> ch.isDigit() }.take(5)
                            isInvalid = false
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = InkPrimary
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ConnectedGreen,
                            unfocusedBorderColor = OutlineStrong,
                            cursorColor = ConnectedGreen
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isInvalid) {
                        Text(
                            text = stringResource(R.string.pair_ip_invalid),
                            style = MaterialTheme.typography.bodyMedium,
                            color = DestructiveRed
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onUpdateDefaultPort(portText)) {
                            showPortDialog = false
                        } else {
                            isInvalid = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ConnectedGreen,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPortDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), color = InkSecondary)
                }
            }
        )
    }
}

@Composable
private fun QualityModeRow(
    title: String,
    description: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .heightIn(min = 52.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) ConnectedGreen else InkSecondary,
            modifier = Modifier.size(22.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) ConnectedGreen else InkPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = InkSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = SurfaceElevated,
            border = BorderStroke(1.dp, OutlineSubtle),
            content = content
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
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
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = InkPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBackground,
                checkedTrackColor = ConnectedGreen,
                uncheckedThumbColor = InkSecondary,
                uncheckedTrackColor = SurfaceHigh,
                uncheckedBorderColor = OutlineStrong
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsKeyValueRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = InkPrimary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary
        )
    }
}

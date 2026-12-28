package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.SleepTimerState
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class TimerInputMode { DURATION, CLOCK }

@Composable
fun SleepTimerSheetContent(
    timerState: SleepTimerState,
    tvName: String?,
    onSetDuration: (hours: Int, minutes: Int, startWhenPlaying: Boolean) -> String?,
    onSetClockTime: (hour24: Int, minute: Int) -> Unit,
    onCancelTimer: () -> Unit,
    onTurnTvOffNow: () -> Unit,
    onClose: () -> Unit
) {
    var mode by remember { mutableStateOf(TimerInputMode.DURATION) }
    var hours by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(30) }
    var startOnPlay by remember { mutableStateOf(timerState.startOnPlay) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showPowerOffConfirm by remember { mutableStateOf(false) }

    val defaultClock = remember {
        Calendar.getInstance().apply { add(Calendar.MINUTE, 30) }
    }
    var clockHour by remember { mutableIntStateOf(defaultClock.get(Calendar.HOUR_OF_DAY)) }
    var clockMinute by remember { mutableIntStateOf((defaultClock.get(Calendar.MINUTE) / 5) * 5 % 60) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.sleep_timer_title),
            style = MaterialTheme.typography.titleLarge,
            color = InkPrimary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
        )
        HorizontalDivider(color = OutlineSubtle)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Active status banner
            if (timerState.isRunning && timerState.targetEpochMs != null) {
                val targetClock = remember(timerState.targetEpochMs) {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timerState.targetEpochMs))
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = ConnectedGreenContainer,
                    border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = ConnectedGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.sleep_timer_active_banner_format, targetClock),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkPrimary
                            )
                        }
                        Text(
                            text = formatTimerCountdown(timerState.remainingSeconds),
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectedGreen
                        )
                    }
                }
            } else if (timerState.isArmedWaitingForPlay && timerState.armedDurationSeconds != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = WarningAmberContainer,
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.sleep_timer_start_on_play),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkPrimary
                        )
                        Text(
                            text = formatShortDuration(timerState.armedDurationSeconds),
                            style = MaterialTheme.typography.labelSmall,
                            color = WarningAmber
                        )
                    }
                }
            }

            // Segmented mode switch: Duration vs Clock time
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = SurfaceHigh,
                border = BorderStroke(1.dp, OutlineSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        TimerInputMode.DURATION to stringResource(R.string.sleep_timer_mode_duration),
                        TimerInputMode.CLOCK to stringResource(R.string.sleep_timer_mode_clock)
                    ).forEach { (option, label) ->
                        val selected = mode == option
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) SurfaceElevated else SurfaceHigh)
                                .clickable {
                                    mode = option
                                    validationError = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) ConnectedGreen else InkSecondary
                            )
                        }
                    }
                }
            }

            if (mode == TimerInputMode.DURATION) {
                // Quick presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "15m" to (0 to 15),
                        "30m" to (0 to 30),
                        "45m" to (0 to 45),
                        "1h" to (1 to 0),
                        "2h" to (2 to 0)
                    ).forEach { (label, hm) ->
                        val selected = hours == hm.first && minutes == hm.second
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    hours = hm.first
                                    minutes = hm.second
                                    validationError = null
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) ConnectedGreenContainer else SurfaceHigh,
                            border = BorderStroke(
                                1.dp,
                                if (selected) ConnectedGreen else OutlineSubtle
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    color = if (selected) ConnectedGreen else InkPrimary
                                )
                            }
                        }
                    }
                }

                // Hours & Minutes steppers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NumberStepperCard(
                        label = stringResource(R.string.sleep_timer_hours),
                        value = String.format(Locale.US, "%02d", hours),
                        onDecrement = {
                            hours = (hours - 1).coerceAtLeast(0)
                            validationError = null
                        },
                        onIncrement = {
                            hours = (hours + 1).coerceAtMost(12)
                            validationError = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberStepperCard(
                        label = stringResource(R.string.sleep_timer_minutes),
                        value = String.format(Locale.US, "%02d", minutes),
                        onDecrement = {
                            minutes = if (minutes == 0) 55 else (minutes - 5).coerceAtLeast(0)
                            validationError = null
                        },
                        onIncrement = {
                            minutes = (minutes + 5) % 60
                            validationError = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Start when audio plays toggle
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { startOnPlay = !startOnPlay },
                    shape = MaterialTheme.shapes.medium,
                    color = SurfaceHigh,
                    border = BorderStroke(1.dp, OutlineSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
                                text = stringResource(R.string.sleep_timer_start_on_play),
                                style = MaterialTheme.typography.bodyLarge,
                                color = InkPrimary
                            )
                            Text(
                                text = stringResource(R.string.sleep_timer_start_on_play_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                        Switch(
                            checked = startOnPlay,
                            onCheckedChange = { startOnPlay = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianBackground,
                                checkedTrackColor = ConnectedGreen,
                                uncheckedThumbColor = InkSecondary,
                                uncheckedTrackColor = SurfaceElevated,
                                uncheckedBorderColor = OutlineStrong
                            )
                        )
                    }
                }
            } else {
                // Clock time 24h selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NumberStepperCard(
                        label = stringResource(R.string.sleep_timer_hours),
                        value = String.format(Locale.US, "%02d", clockHour),
                        onDecrement = { clockHour = (clockHour + 23) % 24 },
                        onIncrement = { clockHour = (clockHour + 1) % 24 },
                        modifier = Modifier.weight(1f)
                    )
                    NumberStepperCard(
                        label = stringResource(R.string.sleep_timer_minutes),
                        value = String.format(Locale.US, "%02d", clockMinute),
                        onDecrement = { clockMinute = (clockMinute + 59) % 60 },
                        onIncrement = { clockMinute = (clockMinute + 1) % 60 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            validationError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DestructiveRed
                )
            }

            // Primary action: Set timer
            Button(
                onClick = {
                    if (mode == TimerInputMode.DURATION) {
                        val err = onSetDuration(hours, minutes, startOnPlay)
                        if (err != null) {
                            validationError = err
                        } else {
                            onClose()
                        }
                    } else {
                        onSetClockTime(clockHour, clockMinute)
                        onClose()
                    }
                },
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ConnectedGreen,
                    contentColor = ObsidianBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("sleep_timer_set_button")
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer_set),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (timerState.isActive) {
                    OutlinedButton(
                        onClick = {
                            onCancelTimer()
                            onClose()
                        },
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, OutlineStrong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("sleep_timer_cancel_button")
                    ) {
                        Text(stringResource(R.string.sleep_timer_cancel))
                    }
                }

                if (tvName != null) {
                    Button(
                        onClick = { showPowerOffConfirm = true },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DestructiveRedContainer,
                            contentColor = DestructiveRed
                        ),
                        border = BorderStroke(1.dp, DestructiveRed.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("power_off_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.sleep_timer_power_off_now))
                    }
                }
            }
        }
    }

    if (showPowerOffConfirm && tvName != null) {
        AlertDialog(
            onDismissRequest = { showPowerOffConfirm = false },
            containerColor = SurfaceElevated,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = { Text(stringResource(R.string.sleep_timer_power_off_confirm_title)) },
            text = { Text(stringResource(R.string.sleep_timer_power_off_confirm_body, tvName)) },
            confirmButton = {
                Button(
                    onClick = {
                        showPowerOffConfirm = false
                        onTurnTvOffNow()
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DestructiveRed,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.sleep_timer_power_off_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPowerOffConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), color = InkSecondary)
                }
            }
        )
    }
}

@Composable
private fun NumberStepperCard(
    label: String,
    value: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = SurfaceHigh,
        border = BorderStroke(1.dp, OutlineSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = InkSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDecrement) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "Decrease $label",
                        tint = InkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = InkPrimary
                    )
                )
                IconButton(onClick = onIncrement) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Increase $label",
                        tint = InkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

fun formatTimerCountdown(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun formatShortDuration(totalSeconds: Long): String {
    val h = totalSeconds / 3600L
    val m = (totalSeconds % 3600L) / 60L
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

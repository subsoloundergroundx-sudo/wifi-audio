package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConnectionState
import com.example.ui.theme.ConnectedGreen
import com.example.ui.theme.ConnectedGreenContainer
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.UnpairedGrayContainer
import com.example.ui.theme.UnpairedGrayDot
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer

/**
 * High-contrast connection status pill shown at the top of the main screen:
 * "Paired · <TV name>" in green, or "Not paired" in gray.
 */
@Composable
fun StatusPill(
    connectionState: ConnectionState,
    tvName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeName = tvName?.takeIf { it.isNotBlank() } ?: "TV"
    val (label, containerColor, contentColor, dotColor, borderColor) = when (connectionState) {
        ConnectionState.PAIRED -> StatusPillColors(
            label = stringResource(R.string.status_paired_format, safeName),
            container = ConnectedGreenContainer,
            content = ConnectedGreen,
            dot = ConnectedGreen,
            border = ConnectedGreen.copy(alpha = 0.45f)
        )
        ConnectionState.CONNECTING -> StatusPillColors(
            label = stringResource(R.string.status_connecting_format, safeName),
            container = WarningAmberContainer,
            content = WarningAmber,
            dot = WarningAmber,
            border = WarningAmber.copy(alpha = 0.4f)
        )
        ConnectionState.UNREACHABLE -> StatusPillColors(
            label = stringResource(R.string.status_offline_format, safeName),
            container = WarningAmberContainer,
            content = WarningAmber,
            dot = WarningAmber,
            border = WarningAmber.copy(alpha = 0.4f)
        )
        ConnectionState.NOT_PAIRED -> StatusPillColors(
            label = stringResource(R.string.status_not_paired),
            container = UnpairedGrayContainer,
            content = InkSecondary,
            dot = UnpairedGrayDot,
            border = OutlineSubtle
        )
    }

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("connection_status_pill")
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(color = dotColor, shape = CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = if (connectionState == ConnectionState.NOT_PAIRED) InkSecondary else contentColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class StatusPillColors(
    val label: String,
    val container: Color,
    val content: Color,
    val dot: Color,
    val border: Color
)

/**
 * Minimalist 3-bar level indicator reflecting active playback on the TV receiver.
 */
@Composable
fun MinimalAudioBars(
    isPlaying: Boolean,
    color: Color = ConnectedGreen,
    inactiveColor: Color = InkPrimary.copy(alpha = 0.28f),
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "audio_bars")
    val phaseA by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar_a"
    )
    val phaseB by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 390, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar_b"
    )
    val phaseC by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 560, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar_c"
    )

    Canvas(
        modifier = modifier
            .width(18.dp)
            .height(14.dp)
    ) {
        val barCount = 3
        val barWidth = size.width * 0.22f
        val gap = (size.width - barWidth * barCount) / (barCount - 1)
        val levels = if (isPlaying) {
            listOf(phaseA, phaseB, phaseC)
        } else {
            listOf(0.28f, 0.28f, 0.28f)
        }
        val fill = if (isPlaying) color else inactiveColor
        levels.forEachIndexed { index, level ->
            val h = size.height * level
            val x = index * (barWidth + gap)
            val y = size.height - h
            drawRoundRect(
                color = fill,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

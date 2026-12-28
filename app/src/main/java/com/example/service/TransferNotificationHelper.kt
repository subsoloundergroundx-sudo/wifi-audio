package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.ActiveMediaSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed class TransferNotificationAction {
    data class SendToTv(val sessionKey: String) : TransferNotificationAction()
    data class Dismiss(val sessionKey: String) : TransferNotificationAction()
}

/**
 * Dispatches Send to TV / Dismiss button taps from the transfer prompt notification back to the app.
 */
object TransferNotificationBus {
    private val _actions = MutableSharedFlow<TransferNotificationAction>(extraBufferCapacity = 8)
    val actions: SharedFlow<TransferNotificationAction> = _actions.asSharedFlow()

    fun emit(action: TransferNotificationAction) {
        _actions.tryEmit(action)
    }
}

class TransferActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionKey = intent.getStringExtra(TransferNotificationHelper.EXTRA_SESSION_KEY) ?: return
        NotificationManagerCompat.from(context).cancel(TransferNotificationHelper.NOTIFICATION_ID)
        when (intent.action) {
            TransferNotificationHelper.ACTION_SEND_TO_TV -> {
                TransferNotificationBus.emit(TransferNotificationAction.SendToTv(sessionKey))
            }
            TransferNotificationHelper.ACTION_DISMISS -> {
                TransferNotificationBus.emit(TransferNotificationAction.Dismiss(sessionKey))
            }
        }
    }
}

/**
 * Posts a minimal, silent, dismissible notification asking whether to send active playback to the TV.
 */
object TransferNotificationHelper {
    const val CHANNEL_ID = "media_transfer_prompt"
    const val NOTIFICATION_ID = 4102
    const val ACTION_SEND_TO_TV = "com.example.action.TRANSFER_SEND_TO_TV"
    const val ACTION_DISMISS = "com.example.action.TRANSFER_DISMISS"
    const val EXTRA_SESSION_KEY = "extra_session_key"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.media_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.media_channel_desc)
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showTransferPrompt(
        context: Context,
        session: ActiveMediaSession,
        tvName: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sendIntent = Intent(context, TransferActionReceiver::class.java).apply {
            action = ACTION_SEND_TO_TV
            putExtra(EXTRA_SESSION_KEY, session.sessionKey)
        }
        val sendPendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            sendIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, TransferActionReceiver::class.java).apply {
            action = ACTION_DISMISS
            putExtra(EXTRA_SESSION_KEY, session.sessionKey)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = context.getString(R.string.media_transfer_prompt_format, session.appName, tvName)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_headset)
            .setContentTitle(session.trackTitle.ifBlank { session.appName })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(dismissPendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, context.getString(R.string.media_send_to_tv), sendPendingIntent)
            .addAction(0, context.getString(R.string.media_dismiss), dismissPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun cancelPrompt(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }
}

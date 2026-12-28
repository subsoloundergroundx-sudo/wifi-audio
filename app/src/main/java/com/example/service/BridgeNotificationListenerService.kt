package com.example.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Bound solely so Android's MediaSessionManager grants access to list active media sessions.
 * Notifications themselves are intentionally ignored and never read, stored, or forwarded.
 */
class BridgeNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Intentionally no-op: notifications are never forwarded.
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Intentionally no-op.
    }
}

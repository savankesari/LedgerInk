package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.LedgerInkApp
import com.example.domain.model.RawNotificationEvent
import com.example.domain.parser.PackageAllowlist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Privacy-First NotificationListenerService:
 * 1. Drops all non-allowlisted packages immediately on line 1 of [onNotificationPosted]
 *    BEFORE reading notification extras or text.
 * 2. Never connects to the network (ZERO internet permission in manifest).
 */
class ExpenseNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.isOngoing) return

        val packageName = sbn.packageName ?: return

        // CRITICAL PRIVACY RULE: Immediately drop any package not in the strict allowlist
        // BEFORE reading notification extras or text!
        if (!PackageAllowlist.isPackageCandidate(packageName)) {
            return
        }

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val postTime = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        val app = applicationContext as? LedgerInkApp ?: return
        val event = RawNotificationEvent(
            packageName = packageName,
            postTime = postTime,
            title = title,
            text = text,
            bigText = bigText,
            isSimulated = false
        )

        serviceScope.launch {
            app.container.notificationIngestionPipeline.ingest(event)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}

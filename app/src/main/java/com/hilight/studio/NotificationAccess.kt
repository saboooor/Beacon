package com.hilight.studio

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context

internal const val LISTENERS_SETTING = "enabled_notification_listeners"

/** Ask about this service specifically. Another app or listener can contain our package name. */
internal fun hasNotificationAccess(ctx: Context): Boolean = try {
    val listener = ComponentName(ctx, NotificationTrigger::class.java)
    ctx.getSystemService(NotificationManager::class.java)
        ?.isNotificationListenerAccessGranted(listener) == true
} catch (_: SecurityException) {
    false
}

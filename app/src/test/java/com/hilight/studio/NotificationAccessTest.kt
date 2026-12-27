package com.hilight.studio

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class NotificationAccessTest {
    @Test fun onlyBeaconListenerGrantsAccess() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val manager = shadowOf(ctx.getSystemService(NotificationManager::class.java))
        val listener = ComponentName(ctx, NotificationTrigger::class.java)
        assertFalse(hasNotificationAccess(ctx))
        manager.setNotificationListenerAccessGranted(ComponentName(ctx.packageName + ".other", listener.className), true)
        manager.setNotificationListenerAccessGranted(ComponentName(ctx.packageName, "OtherService"), true)
        assertFalse(hasNotificationAccess(ctx))
        manager.setNotificationListenerAccessGranted(listener, true)
        assertTrue(hasNotificationAccess(ctx))
        manager.setNotificationListenerAccessGranted(listener, false)
        assertFalse(hasNotificationAccess(ctx))
    }
}

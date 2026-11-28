package com.kakauet.dina.tools

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AndroidAlertSchedulerTest {
    @Test
    fun cancelAndScheduleClearActiveAlertNotifications() {
        val context = RuntimeEnvironment.getApplication()
        val notifications = context.getSystemService(NotificationManager::class.java)
        val scheduler = AndroidAlertScheduler(context)

        notifications.notify("t1".hashCode(), Notification.Builder(context, "dina_alerts").build())
        assertEquals(1, notifications.activeNotifications.size)

        // Even without an existing AlarmManager PendingIntent (e.g. one-shot alert already fired), cancel clears the notification.
        scheduler.cancel(AlertKind.TIMER, "t1")
        assertEquals(0, notifications.activeNotifications.size)

        notifications.notify("a1".hashCode(), Notification.Builder(context, "dina_alerts").build())
        assertEquals(1, notifications.activeNotifications.size)

        // Snoozing/rescheduling an alert clears the ringing notification too.
        scheduler.schedule(AlertKind.ALARM, "a1", System.currentTimeMillis() + 60_000L, "despertar")
        assertEquals(0, notifications.activeNotifications.size)
    }
}

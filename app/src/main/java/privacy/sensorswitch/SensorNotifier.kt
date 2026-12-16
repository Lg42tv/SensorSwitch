/*
 * Sensor Switch - Quick Settings tile to turn system sensors off/on via Shizuku.
 * Copyright (C) 2026 Sensor Switch contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package privacy.sensorswitch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon

/**
 * Shows the Sensor Switch icon in the status bar (next to Wi-Fi etc.) while it is on.
 * Implemented as a silent, ongoing, low-importance notification. It is removed when the switch
 * is turned off, and comes back by itself if the user swipes it away while the switch is on.
 * While the auto turn off timer runs, the notification also shows the time left.
 */
object SensorNotifier {

    private const val CHANNEL_ID = "sensors_off"
    const val NOTIFICATION_ID = 1

    /** [off] = true shows the icon, false removes it, null (state unknown) changes nothing. */
    fun update(context: Context, off: Boolean?) {
        if (off == null) return
        val wasOff = SensorState.isOff(context)
        SensorState.setOff(context, off)
        // The auto turn off timer starts when Sensor Switch goes on, and stops when it goes off.
        // Refreshing while it stays on does not restart it.
        if (off && !wasOff) AutoOff.schedule(context)
        else if (!off) AutoOff.cancel(context)
        else AutoOff.resumeIfNeeded(context) // stays on: restart the timer if it died (force stop)
        AppWatch.sync(context) // the allowed-apps watcher runs only while Sensor Switch is on
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        if (!off) {
            nm.cancel(NOTIFICATION_ID)
            nm.cancel(AutoOff.FAILURE_NOTIFICATION_ID)
            return
        }
        nm.notify(NOTIFICATION_ID, build(context))
    }

    /** The notification for "Sensor Switch is on". Also used by the timer service. */
    fun build(context: Context): Notification {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )

        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            context, 2,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags
        )
        val turnOff = PendingIntent.getBroadcast(
            context, 3,
            Intent(context, SensorWidgetProvider::class.java)
                .setAction(SensorWidgetProvider.ACTION_TOGGLE),
            flags
        )
        val dismissed = PendingIntent.getBroadcast(
            context, 4, Intent(context, NotificationDismissReceiver::class.java), flags
        )

        val tapTurnsOff = SensorState.tapTurnsOff(context)
        val tapLine = context.getString(
            if (tapTurnsOff) R.string.notif_text_tap_off else R.string.notif_text_open
        )
        val pausedLine = if (SensorState.suspended(context)) context.getString(R.string.notif_paused) else null
        val timeLine = AutoOff.remainingText(context) // null when no timer is running
        val lines = listOfNotNull(pausedLine, timeLine)

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_on)
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(lines.firstOrNull() ?: tapLine)
            .setContentIntent(if (tapTurnsOff) turnOff else open)
            .setDeleteIntent(dismissed)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)

        if (lines.isNotEmpty()) {
            builder.setStyle(Notification.BigTextStyle().bigText((lines + tapLine).joinToString("\n")))
        }

        if (!tapTurnsOff) {
            // Tapping opens the app, so keep a one-tap way to turn Sensor Switch off
            builder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_tile_off),
                    context.getString(R.string.notif_action),
                    turnOff
                ).build()
            )
        }
        return builder.build()
    }
}

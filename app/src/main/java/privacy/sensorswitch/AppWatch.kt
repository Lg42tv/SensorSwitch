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
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Allowed apps. While Sensor Switch is on and one of the chosen apps is open, the sensors are
 * allowed (Sensor Switch is "paused"). When that app is left, they are blocked again.
 */
internal object AppWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private const val PROBLEM_CHANNEL_ID = "allowed_apps_problem"
    private const val PROBLEM_NOTIFICATION_ID = 4

    /** The app that was last reported in the foreground. */
    @Volatile
    var lastForeground: String? = null

    /** Set when this phone does not allow detecting the open app. Stays until the app restarts. */
    @Volatile
    var unsupported = false

    /** The watcher only has a job while Sensor Switch is on and at least one app is chosen. */
    fun shouldRun(context: Context): Boolean =
        !unsupported && SensorState.isOff(context) && SensorState.allowedApps(context).isNotEmpty()

    /** Starts or stops the watcher so it matches the state and the chosen apps. */
    fun sync(context: Context) {
        val app = context.applicationContext
        if (shouldRun(app)) {
            if (!AppWatchService.running) {
                try {
                    app.startForegroundService(Intent(app, AppWatchService::class.java))
                } catch (t: Throwable) {
                    // Not allowed right now. It starts the next time Sensor Switch is refreshed.
                }
            }
            return
        }
        app.stopService(Intent(app, AppWatchService::class.java))
        if (SensorState.suspended(app)) {
            SensorState.setSuspended(app, false)
            // Sensor Switch is still on but there is nothing to watch any more: block again
            if (SensorState.isOff(app)) scope.launch { blockAgain(app) }
        }
    }

    /** [foreground] is the open app, or null when the screen is off (counts as left). */
    suspend fun evaluate(context: Context, foreground: String?) {
        val app = context.applicationContext
        val pause = foreground != null && foreground in SensorState.allowedApps(app)
        val paused = SensorState.suspended(app)
        if (pause && !paused) {
            if (setReal(app, false)) {
                SensorState.setSuspended(app, true)
                refreshNotification(app)
            }
        } else if (!pause && paused) {
            if (setReal(app, true)) {
                SensorState.setSuspended(app, false)
                refreshNotification(app)
            }
        }
    }

    /** The phone refused the task stack listener. There is no fallback, so say so once. */
    fun reportUnsupported(context: Context, problem: String) {
        unsupported = true
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                PROBLEM_CHANNEL_ID,
                context.getString(R.string.apps_unsupported_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        nm.notify(
            PROBLEM_NOTIFICATION_ID,
            Notification.Builder(context, PROBLEM_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tile_on)
                .setContentTitle(context.getString(R.string.apps_unsupported_title))
                .setContentText(context.getString(R.string.apps_unsupported_text, problem))
                .setStyle(
                    Notification.BigTextStyle()
                        .bigText(context.getString(R.string.apps_unsupported_text, problem))
                )
                .setAutoCancel(true)
                .build()
        )
    }

    private suspend fun setReal(app: Context, off: Boolean): Boolean = try {
        ShizukuClient.setSensorsOffRaw(app, off) == off
    } catch (t: Throwable) {
        false
    }

    private suspend fun blockAgain(app: Context) {
        setReal(app, true)
        refreshNotification(app)
    }

    private fun refreshNotification(context: Context) {
        if (!SensorState.isOff(context)) return
        context.getSystemService(NotificationManager::class.java)
            ?.notify(SensorNotifier.NOTIFICATION_ID, SensorNotifier.build(context))
    }
}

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
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Started after a restart. Shizuku usually is not running yet, and it can only tell an app that
 * it started while that app is running. So this service stays alive, with a visible notification,
 * until Shizuku is ready, turns Sensor Switch on again and then stops itself.
 */
class ReapplyService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        if (intent?.action == ACTION_CANCEL) {
            finish()
            return START_NOT_STICKY
        }
        if (job == null) {
            job = scope.launch {
                try {
                    waitForShizukuAndApply()
                } finally {
                    finish()
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun waitForShizukuAndApply() {
        withTimeoutOrNull(WAIT_MS) {
            var done = false
            while (!done) {
                when (ShizukuClient.status()) {
                    ShizukuClient.Status.READY -> {
                        try {
                            val off = ShizukuClient.setSensorsOff(applicationContext, true)
                            SensorWidgetProvider.updateAll(applicationContext, off)
                            if (off) {
                                AutoOff.schedule(applicationContext) // start the timer again
                                done = true
                            }
                        } catch (t: Throwable) {
                            // Not ready after all. Try again.
                        }
                    }
                    // Without the permission there is nothing we can do
                    ShizukuClient.Status.NEED_PERMISSION -> done = true
                    ShizukuClient.Status.NOT_RUNNING -> Unit
                }
                if (!done) delay(3_000)
            }
        }
    }

    private fun finish() {
        job?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID, getString(R.string.reapply_channel), NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
        val cancel = PendingIntent.getService(
            this, 5,
            Intent(this, ReapplyService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_on)
            .setContentTitle(getString(R.string.reapply_title))
            .setContentText(getString(R.string.reapply_text))
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_tile_off),
                    getString(R.string.reapply_cancel),
                    cancel
                ).build()
            )
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "reapply"
        private const val NOTIFICATION_ID = 2
        private const val ACTION_CANCEL = "privacy.sensorswitch.action.CANCEL_REAPPLY"
        private const val WAIT_MS = 30 * 60_000L // give up after 30 minutes
    }
}

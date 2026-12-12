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

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/** Home screen widget that mirrors the Quick Settings tile. 1x1 by default, resizable. */
class SensorWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // Draw something right away, then fill in the real state.
        render(context, manager, ids, null)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            try {
                awaitBinder()
                val off = if (ShizukuClient.status() == ShizukuClient.Status.READY) {
                    ShizukuClient.isSensorsOff(context.applicationContext)
                } else null
                render(context, manager, ids, off)
                SensorNotifier.update(context, off)
            } catch (t: Throwable) {
                render(context, manager, ids, null)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        render(context, manager, intArrayOf(appWidgetId), null)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE) toggle(context.applicationContext)
    }

    private fun toggle(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            try {
                awaitBinder()
                if (ShizukuClient.status() != ShizukuClient.Status.READY) {
                    Toast.makeText(context, R.string.widget_setup, Toast.LENGTH_LONG).show()
                    updateAll(context, null)
                    return@launch
                }
                val currentlyOff = ShizukuClient.isSensorsOff(context)
                val nowOff = ShizukuClient.setSensorsOff(context, !currentlyOff)
                updateAll(context, nowOff)
            } catch (t: Throwable) {
                Toast.makeText(context, R.string.tile_error, Toast.LENGTH_SHORT).show()
                updateAll(context, null)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "privacy.sensorswitch.action.TOGGLE_SENSORS"

        /** Re-draws every placed widget. [off] = true when sensors are off, null if unknown. */
        fun updateAll(context: Context, off: Boolean?) {
            SensorNotifier.update(context, off)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SensorWidgetProvider::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids, off)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, off: Boolean?) {
            // Unknown state: keep showing the last one we knew
            val active = off ?: SensorState.isOff(context)
            val ready = ShizukuClient.status() == ShizukuClient.Status.READY
            val colors = WidgetColors.resolve(context)
            // Only the background follows the palette. The icon and text always stay white.
            val background = if (active) colors.active else colors.inactive
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_sensor)
                views.setImageViewResource(
                    R.id.widget_icon,
                    if (active) R.drawable.ic_tile_on else R.drawable.ic_tile_off
                )
                views.setImageViewBitmap(R.id.widget_bg, backgroundBitmap(context, manager, id, background))
                views.setInt(R.id.widget_icon, "setColorFilter", Color.WHITE)
                views.setTextViewText(
                    R.id.widget_state,
                    context.getString(if (active) R.string.tile_on else R.string.tile_off)
                )
                views.setOnClickPendingIntent(R.id.widget_root, clickIntent(context, ready))
                manager.updateAppWidget(id, views)
            }
        }

        /** A rounded rectangle in [color], drawn at the size the widget currently has. */
        private fun backgroundBitmap(context: Context, manager: AppWidgetManager, id: Int, color: Int): Bitmap {
            val options = manager.getAppWidgetOptions(id)
            val metrics = context.resources.displayMetrics
            val landscape =
                context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val widthDp = options.getInt(
                if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 72
            ).coerceAtLeast(40)
            val heightDp = options.getInt(
                if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 72
            ).coerceAtLeast(40)
            val width = (widthDp * metrics.density).toInt().coerceIn(1, 1200)
            val height = (heightDp * metrics.density).toInt().coerceIn(1, 1200)

            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = color }
            val radius = 16 * metrics.density
            Canvas(bitmap).drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, paint)
            return bitmap
        }

        private fun clickIntent(context: Context, ready: Boolean): PendingIntent {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (ready) {
                val intent = Intent(context, SensorWidgetProvider::class.java).setAction(ACTION_TOGGLE)
                PendingIntent.getBroadcast(context, 0, intent, flags)
            } else {
                val intent = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                PendingIntent.getActivity(context, 1, intent, flags)
            }
        }

        /** After a cold start, Shizuku's binder can take a moment to arrive. */
        private suspend fun awaitBinder() {
            withTimeoutOrNull(2_000) {
                while (!Shizuku.pingBinder()) delay(100)
            }
        }
    }
}

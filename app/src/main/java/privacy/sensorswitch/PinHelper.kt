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

import android.app.Activity
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.function.Consumer

/**
 * Asks Android to add the Quick Settings tile or the home screen widget.
 * Newer Android versions show a system prompt. Others get step by step instructions.
 */
internal object PinHelper {

    fun requestAddTile(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && requestAddTileApi33(activity)) {
            return
        }
        showInstructions(activity, R.string.add_tile_manual_title, R.string.add_tile_manual)
    }

    fun requestPinWidget(activity: Activity) {
        val pinned = try {
            val manager = AppWidgetManager.getInstance(activity)
            manager != null && manager.isRequestPinAppWidgetSupported &&
                    manager.requestPinAppWidget(
                        ComponentName(activity, SensorWidgetProvider::class.java), null, null
                    )
        } catch (e: Exception) {
            false
        }
        if (!pinned) {
            showInstructions(activity, R.string.add_widget_manual_title, R.string.add_widget_manual)
        }
    }

    private fun showInstructions(activity: Activity, titleRes: Int, messageRes: Int) {
        if (activity.isFinishing) return
        MaterialAlertDialogBuilder(activity)
            .setTitle(titleRes)
            .setMessage(messageRes)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    /** Returns true if the system prompt was requested. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestAddTileApi33(activity: Activity): Boolean = try {
        val manager = activity.getSystemService(StatusBarManager::class.java)
        if (manager == null) {
            false
        } else {
            manager.requestAddTileService(
                ComponentName(activity, SensorTileService::class.java),
                activity.getString(R.string.tile_label),
                Icon.createWithResource(activity, R.drawable.ic_tile_off),
                activity.mainExecutor,
                Consumer { result ->
                    // 0 = user said no, 1 = already added, 2 = added, 1000 and up = error
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ||
                        result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                    ) {
                        SensorState.setTileAdded(activity, true)
                    }
                    when {
                        result == null || result < 0 || result >= 1000 ->
                            showInstructions(
                                activity, R.string.add_tile_manual_title, R.string.add_tile_manual
                            )
                        result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                            Toast.makeText(activity, R.string.add_tile_already, Toast.LENGTH_SHORT).show()
                        result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                            Toast.makeText(activity, R.string.add_tile_added, Toast.LENGTH_SHORT).show()
                    }
                }
            )
            true
        }
    } catch (e: Exception) {
        false
    }
}

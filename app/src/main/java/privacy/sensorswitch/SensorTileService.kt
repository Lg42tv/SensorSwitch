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
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SensorTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        SensorState.setTileAdded(applicationContext, true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        SensorState.setTileAdded(applicationContext, false)
    }

    override fun onStartListening() {
        super.onStartListening()
        // Only called while the tile is in Quick Settings, so this also covers tiles added before
        SensorState.setTileAdded(applicationContext, true)
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (ShizukuClient.status() != ShizukuClient.Status.READY) {
            openApp()
            return
        }
        job?.cancel()
        job = scope.launch {
            try {
                val currentlyOff = ShizukuClient.isSensorsOff(applicationContext)
                val nowOff = ShizukuClient.setSensorsOff(applicationContext, !currentlyOff)
                render(if (nowOff) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, null)
                SensorWidgetProvider.updateAll(applicationContext, nowOff)
            } catch (t: Throwable) {
                render(Tile.STATE_UNAVAILABLE, getString(R.string.tile_error))
            }
        }
    }

    private fun refresh() {
        if (ShizukuClient.status() != ShizukuClient.Status.READY) {
            render(Tile.STATE_INACTIVE, getString(R.string.tile_setup))
            return
        }
        job?.cancel()
        job = scope.launch {
            try {
                val off = ShizukuClient.isSensorsOff(applicationContext)
                render(if (off) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE, null)
                SensorWidgetProvider.updateAll(applicationContext, off)
            } catch (t: Throwable) {
                render(Tile.STATE_UNAVAILABLE, getString(R.string.tile_error))
            }
        }
    }

    private fun render(state: Int, subtitle: String?) {
        val tile = qsTile ?: return
        tile.state = state
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(
            this,
            if (state == Tile.STATE_ACTIVE) R.drawable.ic_tile_on else R.drawable.ic_tile_off
        )
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = subtitle ?: when (state) {
                Tile.STATE_ACTIVE -> getString(R.string.tile_on)
                Tile.STATE_INACTIVE -> getString(R.string.tile_off)
                else -> null
            }
        }
        tile.updateTile()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

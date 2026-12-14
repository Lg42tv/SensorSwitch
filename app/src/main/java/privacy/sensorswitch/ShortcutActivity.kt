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

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Opened by the launcher shortcuts. It has no screen: it does the action, shows a short message
 * and closes. It is not exported, so only the launcher can open it, and it needs no setting.
 */
class ShortcutActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent.action
        lifecycleScope.launch {
            val result = withTimeoutOrNull(12_000L) { Automation.run(applicationContext, action) }
            val message = when (result) {
                true -> R.string.state_on
                false -> R.string.state_off
                null -> R.string.widget_setup // Shizuku is not ready
            }
            Toast.makeText(this@ShortcutActivity, message, Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}

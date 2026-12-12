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

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors

/**
 * Background colors for the home screen widget.
 *
 * On: the palette's primary color (its container color in dark mode), so it follows the
 * mode and palette chosen in Settings. Both are dark enough for the white icon.
 * Off: the Satfix slate grey with a small touch of the palette color mixed in.
 */
internal class WidgetColors(val active: Int, val inactive: Int) {
    companion object {
        /** Slate grey for the off state. */
        private const val GREY = 0xFF455A64.toInt()

        /** How much of the palette color is mixed into the grey: 0 = pure grey, 1 = full palette. */
        private const val PALETTE_TINT = 0.2f

        fun resolve(context: Context): WidgetColors {
            val night = ThemeHelper.isNight(context)
            val themed = ContextThemeWrapper(
                context, if (night) R.style.ThemeDark else R.style.ThemeLight
            )
            ThemeHelper.applyOverlays(context, themed.theme)

            val active = if (night) {
                MaterialColors.getColor(
                    themed, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF3D5F90.toInt()
                )
            } else {
                MaterialColors.getColor(
                    themed, com.google.android.material.R.attr.colorPrimary, 0xFF3D5F90.toInt()
                )
            }
            return WidgetColors(
                active = active,
                inactive = ColorUtils.blendARGB(GREY, active, PALETTE_TINT)
            )
        }
    }
}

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
import com.google.android.material.color.MaterialColors

/**
 * Background colors for the home screen widget, taken from the app's current mode and palette.
 * Both are dark enough for the white icon: the on color is the palette's primary (its container
 * in dark mode) and the off color is a dark neutral surface tinted by the palette.
 */
internal class WidgetColors(val active: Int, val inactive: Int) {
    companion object {
        fun resolve(context: Context): WidgetColors {
            val night = ThemeHelper.isNight(context)
            val themed = ContextThemeWrapper(
                context, if (night) R.style.ThemeDark else R.style.ThemeLight
            )
            ThemeHelper.applyOverlays(context, themed.theme)

            fun color(attr: Int, fallback: Int) = MaterialColors.getColor(themed, attr, fallback)
            return if (night) {
                WidgetColors(
                    active = color(
                        com.google.android.material.R.attr.colorPrimaryContainer, 0xFF3D5F90.toInt()
                    ),
                    inactive = color(
                        com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFF3C4046.toInt()
                    )
                )
            } else {
                WidgetColors(
                    active = color(com.google.android.material.R.attr.colorPrimary, 0xFF3D5F90.toInt()),
                    inactive = color(
                        com.google.android.material.R.attr.colorSurfaceInverse, 0xFF3C4046.toInt()
                    )
                )
            }
        }
    }
}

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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.google.android.material.color.MaterialColors

/**
 * A round preview of a color palette: the top half is the primary color, the bottom left is the
 * tertiary color and the bottom right is the secondary color. A selected palette gets a ring and
 * a check mark in the middle.
 */
internal class PaletteSwatchView(
    context: Context,
    private val colors: IntArray,
    selected: Boolean
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private val check = Path()
    private val density = context.resources.displayMetrics.density
    private val ringSelected = MaterialColors.getColor(
        context, com.google.android.material.R.attr.colorOnSurface, Color.BLACK
    )
    private val ringIdle = MaterialColors.getColor(
        context, com.google.android.material.R.attr.colorOutlineVariant, Color.GRAY
    )
    private val centerFill = MaterialColors.getColor(
        context, com.google.android.material.R.attr.colorSurface, Color.WHITE
    )
    private val checkColor = MaterialColors.getColor(
        context, com.google.android.material.R.attr.colorOnSurface, Color.BLACK
    )

    init {
        isSelected = selected
        isClickable = true
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val selected = isSelected
        val stroke = (if (selected) 3 else 1) * density
        val ringRadius = minOf(cx, cy) - stroke / 2f
        val gap = 4 * density
        val radius = ringRadius - stroke / 2f - gap

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = if (selected) ringSelected else ringIdle
        canvas.drawCircle(cx, cy, ringRadius, paint)

        paint.style = Paint.Style.FILL
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        paint.color = colors[0] // primary: top half
        canvas.drawArc(oval, 180f, 180f, true, paint)
        paint.color = colors[2] // tertiary: bottom left
        canvas.drawArc(oval, 90f, 90f, true, paint)
        paint.color = colors[1] // secondary: bottom right
        canvas.drawArc(oval, 0f, 90f, true, paint)

        if (selected) {
            val badge = radius * 0.5f
            paint.color = centerFill
            canvas.drawCircle(cx, cy, badge, paint)
            check.reset()
            check.moveTo(cx - badge * 0.45f, cy + badge * 0.02f)
            check.lineTo(cx - badge * 0.1f, cy + badge * 0.38f)
            check.lineTo(cx + badge * 0.5f, cy - badge * 0.35f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * density
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = checkColor
            canvas.drawPath(check, paint)
            paint.strokeCap = Paint.Cap.BUTT
            paint.strokeJoin = Paint.Join.MITER
        }
    }
}

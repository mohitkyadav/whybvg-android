package com.mohitkyadav.whybvg.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.content.ContextCompat
import com.mohitkyadav.whybvg.ui.StopLogo
import kotlin.math.roundToInt

/**
 * Map pins: the logos of all modes at a stop on one pill (a circle for a
 * single mode), centred on the stop. Train stations are the biggest, stops
 * with only buses the smallest; the size is the same at every zoom. Stops with
 * the same modes share one picture.
 */
internal object StopPins {
    private const val SPACING = 4f
    /** Everything below is drawn this much smaller, so the pins cover less of the map. */
    private const val SCALE = 0.8f
    /** Around the pill, for its shadow. */
    const val MARGIN = 3f

    fun image(logos: List<StopLogo>): String =
        "wb-pin-" + if (logos.isEmpty()) "unknown" else logos.joinToString("-") { it.name.lowercase() }

    /** In dp, before [SCALE]. */
    private fun logoSize(logos: List<StopLogo>): Float = when {
        logos.any { it.isRail } -> 22f
        logos == listOf(StopLogo.BUS) -> 15f
        else -> 18f
    }

    /** On the map, in dp. */
    fun height(logos: List<StopLogo>): Float = fullHeight(logos) * SCALE

    private fun fullHeight(logos: List<StopLogo>): Float = (logoSize(logos) * 1.4f).roundToInt().toFloat()

    private fun StopLogo.width(size: Float) = if (isSquare) size * StopLogo.SQUARE_SCALE else size
    /** Square logos need more room in the round ends. */
    private fun StopLogo.endPadding() = if (isSquare) 6f else 4f

    private fun fullWidth(logos: List<StopLogo>): Float {
        if (logos.size < 2) return fullHeight(logos)
        val size = logoSize(logos)
        return logos.first().endPadding() + logos.last().endPadding() +
            logos.sumOf { it.width(size).toDouble() }.toFloat() + SPACING * (logos.size - 1)
    }

    fun bitmap(context: Context, logos: List<StopLogo>, dark: Boolean): Bitmap {
        val metrics = context.resources.displayMetrics
        val px = metrics.density
        val w = fullWidth(logos)
        val h = fullHeight(logos)
        val bitmap = Bitmap.createBitmap(
            ((w * SCALE + 2 * MARGIN) * px).roundToInt(), ((h * SCALE + 2 * MARGIN) * px).roundToInt(), Bitmap.Config.ARGB_8888,
        )
        bitmap.density = metrics.densityDpi // MapLibre draws it at this density
        val canvas = Canvas(bitmap)
        canvas.scale(px, px)
        canvas.translate(MARGIN, MARGIN)
        canvas.scale(SCALE, SCALE)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (dark) "#45474D" else "#FFFFFF")
            setShadowLayer(2f, 0f, 1f, Color.argb(77, 0, 0, 0))
        }
        canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, fill)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
            color = if (dark) Color.argb(60, 255, 255, 255) else Color.argb(31, 0, 0, 0)
        }
        canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, edge)

        if (logos.isEmpty()) { // modes unknown: a neutral dot
            canvas.drawCircle(w / 2, h / 2, h / 5, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#8E8E93") })
            return bitmap
        }
        val size = logoSize(logos)
        var x = if (logos.size == 1) (w - logos[0].width(size)) / 2 else logos[0].endPadding()
        for (logo in logos) {
            val side = logo.width(size)
            canvas.save()
            canvas.translate(x, (h - side) / 2)
            if (logo.isSquare) {
                val r = size * StopLogo.SQUARE_CORNER
                canvas.clipPath(Path().apply { addRoundRect(0f, 0f, side, side, r, r, Path.Direction.CW) })
            }
            // vector drawables need whole-pixel bounds: draw big, scaled down
            ContextCompat.getDrawable(context, logo.drawable)?.apply {
                canvas.scale(side / 1000f, side / 1000f)
                setBounds(0, 0, 1000, 1000)
                draw(canvas)
            }
            canvas.restore()
            x += side + SPACING
        }
        return bitmap
    }
}

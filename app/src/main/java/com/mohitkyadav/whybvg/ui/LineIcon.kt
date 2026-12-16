package com.mohitkyadav.whybvg.ui

import androidx.annotation.DrawableRes
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Line

/**
 * The official sign of an S-Bahn (pill) or U-Bahn (rectangle) line. Drawings:
 * https://commons.wikimedia.org/wiki/Template:Berlin_transit_icons
 * (NordNordWest, F84, Minoa; public domain). Colours: VBB's passenger
 * information handbook, May 2022. The iOS app has the same set.
 */
data class LineIcon(
    val name: String,
    val background: String,
    @DrawableRes val drawable: Int,
    val isPill: Boolean,
) {
    /** The lettering's colour; U4's yellow is the only one with dark text. */
    val foreground: String get() = if (name == "U4") "#191919" else "#FFFFFF"

    /** Width / height of the drawing. */
    val aspect: Float get() = if (isPill) SUBURBAN_ASPECT else SUBWAY_ASPECT

    private data class Sign(val color: String, @DrawableRes val drawable: Int)

    companion object {
        const val SUBURBAN_ASPECT = 1797f / 897f
        const val SUBWAY_ASPECT = 1514f / 897f

        private val suburban = mapOf(
            "S1" to Sign("#DA6BA2", R.drawable.line_s1),
            "S15" to Sign("#DA6BA2", R.drawable.line_s15),
            "S2" to Sign("#007734", R.drawable.line_s2),
            "S25" to Sign("#007734", R.drawable.line_s25),
            "S26" to Sign("#007734", R.drawable.line_s26),
            "S3" to Sign("#0066AD", R.drawable.line_s3),
            "S41" to Sign("#AD5937", R.drawable.line_s41),
            "S42" to Sign("#CB6418", R.drawable.line_s42),
            "S45" to Sign("#CD9C53", R.drawable.line_s45),
            "S46" to Sign("#CD9C53", R.drawable.line_s46),
            "S47" to Sign("#CD9C53", R.drawable.line_s47),
            "S5" to Sign("#EB7405", R.drawable.line_s5),
            "S7" to Sign("#816DA6", R.drawable.line_s7),
            "S75" to Sign("#816DA6", R.drawable.line_s75),
            "S8" to Sign("#66AA22", R.drawable.line_s8),
            "S85" to Sign("#66AA22", R.drawable.line_s85),
            "S9" to Sign("#992746", R.drawable.line_s9),
        )
        private val subway = mapOf(
            "U1" to Sign("#7DAD4C", R.drawable.line_u1),
            "U2" to Sign("#DA421E", R.drawable.line_u2),
            "U3" to Sign("#16683D", R.drawable.line_u3),
            "U4" to Sign("#F0D722", R.drawable.line_u4),
            "U5" to Sign("#7E5330", R.drawable.line_u5),
            "U6" to Sign("#8C6DAB", R.drawable.line_u6),
            "U7" to Sign("#009BD5", R.drawable.line_u7),
            "U8" to Sign("#224F86", R.drawable.line_u8),
            "U9" to Sign("#F3791D", R.drawable.line_u9),
        )

        val all: List<LineIcon> =
            suburban.map { (name, s) -> LineIcon(name, s.color, s.drawable, isPill = true) } +
                subway.map { (name, s) -> LineIcon(name, s.color, s.drawable, isPill = false) }
        private val byName = all.associateBy { it.name }

        /**
         * Null for other modes (also for a replacement bus named after the
         * line it replaces) and for lines without a drawing.
         */
        fun of(line: Line): LineIcon? {
            val icon = byName[line.name] ?: return null
            return icon.takeIf { line.product == if (it.isPill) "suburban" else "subway" }
        }
    }
}

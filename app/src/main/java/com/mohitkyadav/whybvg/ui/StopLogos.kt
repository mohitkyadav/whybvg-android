package com.mohitkyadav.whybvg.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Stop

/**
 * The official logo of a mode, as on the signs at its stops (product logos
 * © VBB / BVG), in the order they're shown ("S+U"). Regional trains have none
 * here: they get a train symbol, and only where no S-Bahn stops.
 */
enum class StopLogo(
    @DrawableRes val drawable: Int,
    @StringRes val label: Int,
    val isSquare: Boolean = false,
    val isRail: Boolean = false,
) {
    REGIONAL(R.drawable.logo_regional, R.string.mode_regional, isRail = true),
    SUBURBAN(R.drawable.logo_suburban, R.string.mode_suburban, isRail = true),
    SUBWAY(R.drawable.logo_subway, R.string.mode_subway, isSquare = true, isRail = true),
    TRAM(R.drawable.logo_tram, R.string.mode_tram, isSquare = true),
    BUS(R.drawable.logo_bus, R.string.mode_bus),
    FERRY(R.drawable.logo_ferry, R.string.mode_ferry),
    ;

    companion object {
        /** A square looks bigger than a circle of the same size, so it's drawn a little smaller… */
        const val SQUARE_SCALE = 0.9f
        /** …with corners rounded by this share of the logo's size. */
        const val SQUARE_CORNER = 0.15f
    }
}

/** The logos of every mode that serves this stop; empty when the modes are unknown. */
val Stop.logos: List<StopLogo>
    get() {
        val p = products ?: return emptyList()
        return StopLogo.entries.filter {
            when (it) {
                StopLogo.REGIONAL -> (p.regional == true || p.express == true) && p.suburban != true
                StopLogo.SUBURBAN -> p.suburban == true
                StopLogo.SUBWAY -> p.subway == true
                StopLogo.TRAM -> p.tram == true
                StopLogo.BUS -> p.bus == true
                StopLogo.FERRY -> p.ferry == true
            }
        }
    }

/** U-Bahn, S-Bahn or regional trains stop here. */
val Stop.isRailStation: Boolean get() = logos.any { it.isRail }

/** A stop's logos side by side, growing with the system font size. */
@Composable
fun StopLogos(stop: Stop, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val logos = stop.logos
    if (logos.isEmpty()) return
    val full = size * badgeScale()
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        logos.forEach { logo ->
            Image(
                painterResource(logo.drawable),
                contentDescription = stringResource(logo.label),
                modifier = if (logo.isSquare) {
                    Modifier.size(full * StopLogo.SQUARE_SCALE).clip(RoundedCornerShape(full * StopLogo.SQUARE_CORNER))
                } else {
                    Modifier.size(full)
                },
            )
        }
    }
}

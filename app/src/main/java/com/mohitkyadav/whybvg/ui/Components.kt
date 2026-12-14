package com.mohitkyadav.whybvg.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Subway
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.ApiException
import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.LocationProvider
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** A line's name on its colour, e.g. a blue "U2". */
@Composable
fun LineBadge(line: Line, modifier: Modifier = Modifier, compact: Boolean = false) {
    val (fg, bg) = line.badgeColors
    Box(
        modifier = modifier
            .sizeIn(minWidth = if (compact) 30.dp else 42.dp, minHeight = if (compact) 20.dp else 26.dp)
            .background(bg, RoundedCornerShape(if (compact) 4.dp else 6.dp))
            .padding(horizontal = if (compact) 4.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            line.name ?: "?",
            color = fg,
            fontSize = if (compact) 11.sp else 13.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
    }
}

fun productIcon(product: String?): ImageVector = when (product) {
    "subway" -> Icons.Filled.Subway
    "suburban", "regional", "express" -> Icons.Filled.Train
    "tram" -> Icons.Filled.Tram
    "bus" -> Icons.Filled.DirectionsBus
    "ferry" -> Icons.Filled.DirectionsBoat
    else -> Icons.Filled.Place
}

/** The stop's main mode as a white glyph on its colour. */
@Composable
fun ProductIcon(product: String?, size: Dp = 36.dp) {
    Box(
        Modifier.size(size).background(productColor(product), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(productIcon(product), contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.55f))
    }
}

/** A Material "nothing here" screen: icon, title, message and an action. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    action: @Composable (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (message != null) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Box(Modifier.padding(top = 8.dp)) { action() }
        }
    }
}

/** "now", ticking once a second (on the second). */
@Composable
fun rememberNow(): State<Instant> = produceState(Instant.now()) {
    while (true) {
        delay(1000 - System.currentTimeMillis() % 1000)
        value = Instant.now()
    }
}

/** A distance in two significant digits: "53 m", "460 m", "1.2 km", "12 km". */
fun formatDistance(metres: Double): String {
    val nf = NumberFormat.getNumberInstance()
    if (metres < 1000) {
        val m = round2(metres).roundToInt().coerceAtLeast(1)
        return "${nf.format(m)} m"
    }
    val km = round2(metres) / 1000
    nf.maximumFractionDigits = if (km < 10) 1 else 0
    return "${nf.format(km)} km"
}

private fun round2(x: Double): Double {
    if (x <= 0) return 0.0
    val mag = 10.0.pow(kotlin.math.floor(log10(x)) - 1)
    return (x / mag).roundToInt() * mag
}

/** Clock time in the phone's 12/24-hour style. */
fun formatClock(context: Context, instant: Instant): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return DateTimeFormatter.ofPattern(pattern).withZone(ZoneId.systemDefault()).format(instant)
}

@Composable
fun clock(instant: Instant): String = formatClock(LocalContext.current, instant)

/** A sentence for what went wrong (says what happened, not what to do). */
@Composable
fun errorMessage(error: Throwable): String = when (error) {
    is ApiException -> when (error.kind) {
        ApiException.Kind.RATE_LIMITED -> stringResource(R.string.error_rate_limited)
        ApiException.Kind.OUTAGE -> stringResource(R.string.error_outage)
        ApiException.Kind.HTTP -> stringResource(R.string.error_http, error.status ?: 0)
        ApiException.Kind.NETWORK -> stringResource(R.string.error_network)
        ApiException.Kind.BAD_DATA -> stringResource(R.string.error_bad_data)
    }
    is LocationProvider.Unavailable, is LocationProvider.Disabled -> stringResource(R.string.error_location)
    else -> stringResource(R.string.error_generic)
}

/** Bare numbers are tracks ("Pl. 2"); bus bays already carry their own label. */
@Composable
fun platformLabel(platform: String?): String? {
    if (platform.isNullOrEmpty()) return null
    return if (platform.all { it.isDigit() }) stringResource(R.string.platform, platform) else platform
}

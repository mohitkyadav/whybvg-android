package com.mohitkyadav.whybvg.ui

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.ApiException
import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.LocationProvider
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Line badges grow with the system font size, up to 1.5×, so directions keep their room. */
@Composable
internal fun badgeScale(): Float = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/** The badge box of a departure row, the same for every line. */
@Composable
fun departureBadgeSize(): DpSize = DpSize(40.dp, 26.dp) * badgeScale()

/**
 * The line badge of a departure row: every line in the same 40 × 26 box with
 * the same lettering, in the line's colour. The shape tells the mode, like on
 * the official signs: S-Bahn a pill, U-Bahn a rectangle, the rest rounded.
 */
@Composable
fun DepartureBadge(line: Line, modifier: Modifier = Modifier) {
    val size = departureBadgeSize()
    val name = line.name ?: "?"
    BadgeText(
        name = name,
        colors = line.badgeColors,
        shape = when (line.product) {
            "suburban" -> CircleShape
            "subway" -> RectangleShape
            else -> RoundedCornerShape(4.dp)
        },
        size = size,
        // "RB23": a bit smaller, to fit the same box
        lettering = size.height * (if (name.length > 3) 12.3f / 26f else 15f / 26f),
        modifier = modifier,
    )
}

/**
 * A line's sign outside the departure lists: the official icon for S- and
 * U-Bahn lines, else its name on its colour. All are equally wide (44 dp, or
 * 36 dp when [compact]), so no line looks more important than another.
 */
@Composable
fun LineBadge(line: Line, modifier: Modifier = Modifier, compact: Boolean = false) {
    val height = (if (compact) 18.dp else 22.dp) * badgeScale()
    val width = height * LineIcon.SUBURBAN_ASPECT
    val icon = LineIcon.of(line)
    if (icon != null) {
        Image(
            painter = painterResource(icon.drawable),
            contentDescription = icon.name,
            modifier = modifier.size(width, width / icon.aspect),
        )
    } else {
        val name = line.name ?: "?"
        BadgeText(
            name = name,
            colors = line.badgeColors,
            shape = RoundedCornerShape(4.dp),
            size = DpSize(width, height),
            lettering = height * (if (name.length > 3) 0.6f else 0.72f),
            modifier = modifier,
        )
    }
}

/** [name] centred in a box of [size], wider only if it doesn't fit. */
@Composable
private fun BadgeText(
    name: String,
    colors: Pair<Color, Color>,
    shape: Shape,
    size: DpSize,
    lettering: Dp,
    modifier: Modifier = Modifier,
) {
    val (fg, bg) = colors
    // dp → sp: the box already follows the font size
    val fontSize = with(LocalDensity.current) { lettering.toSp() }
    Box(
        modifier = modifier
            .height(size.height)
            .widthIn(min = size.width)
            .background(bg, shape)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            color = fg,
            style = TextStyle(
                fontSize = fontSize,
                lineHeight = fontSize * 1.15f,
                fontWeight = FontWeight.Black,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            ),
            maxLines = 1,
            softWrap = false,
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

/** "28 Dec", in the app's language. */
@Composable
fun shortDay(instant: Instant): String {
    val locale = LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
        .withZone(ZoneId.systemDefault()).format(instant)
}

/** The light tick of a switch, for a ☆ turned on or off. */
fun View.tickToggle(on: Boolean) {
    performHapticFeedback(
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.CONTEXT_CLICK
            on -> HapticFeedbackConstants.TOGGLE_ON
            else -> HapticFeedbackConstants.TOGGLE_OFF
        },
    )
}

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

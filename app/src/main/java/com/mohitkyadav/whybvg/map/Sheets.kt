package com.mohitkyadav.whybvg.map

import android.text.format.DateFormat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.DepartureBoards
import com.mohitkyadav.whybvg.core.Disruption
import com.mohitkyadav.whybvg.core.Line
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.StopPair
import com.mohitkyadav.whybvg.core.Stopover
import com.mohitkyadav.whybvg.core.TripRef
import com.mohitkyadav.whybvg.core.TripRoute
import com.mohitkyadav.whybvg.core.around
import com.mohitkyadav.whybvg.core.displayName
import com.mohitkyadav.whybvg.core.progress
import com.mohitkyadav.whybvg.ui.BoardBody
import com.mohitkyadav.whybvg.ui.DisruptionCard
import com.mohitkyadav.whybvg.ui.FocusSession
import com.mohitkyadav.whybvg.ui.LineBadge
import com.mohitkyadav.whybvg.ui.StopLogos
import com.mohitkyadav.whybvg.ui.badgeColors
import com.mohitkyadav.whybvg.ui.clock
import com.mohitkyadav.whybvg.ui.dot
import com.mohitkyadav.whybvg.ui.errorMessage
import com.mohitkyadav.whybvg.ui.formatDistance
import com.mohitkyadav.whybvg.ui.platformLabel
import com.mohitkyadav.whybvg.ui.productIcon
import com.mohitkyadav.whybvg.ui.rememberNow
import com.mohitkyadav.whybvg.ui.tickToggle
import com.mohitkyadav.whybvg.ui.transit
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** One stop's live board in the map's bottom sheet. */
@Composable
fun StopSheetContent(
    boards: DepartureBoards,
    stop: Stop,
    here: Coordinate?,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onOpenTrip: (TripRef) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val now = rememberNow()
    // Load on demand (1 call; skipped if loaded in the last minute).
    LaunchedEffect(stop.id) { boards.ensureLoaded(stop.id) }
    val board = boards.board(stop.id)
    val view = LocalView.current

    LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "header") {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        displayName(stop.name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StopLogos(stop, size = 22.dp)
                        DistanceLine(stop, here)
                    }
                }
                if (board?.isLoading == true) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                } else {
                    IconButton(onClick = { scope.launch { boards.load(stop.id) } }) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
                    }
                }
                IconToggleButton(checked = isFavourite, onCheckedChange = { view.tickToggle(it); onToggleFavourite() }) {
                    if (isFavourite) {
                        Icon(Icons.Filled.Star, stringResource(R.string.remove_favourite), tint = MaterialTheme.colorScheme.primary)
                    } else {
                        Icon(Icons.Filled.StarOutline, stringResource(R.string.add_favourite))
                    }
                }
            }
        }
        if (board != null) {
            item(key = "board") {
                Card(
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Spacer(Modifier.height(4.dp))
                    BoardBody(board, now, onOpenTrip)
                }
            }
        }
    }
}

/** Walking time when close (straight line × 1.3 at 4.8 km/h), else the distance. */
@Composable
private fun DistanceLine(stop: Stop, here: Coordinate?) {
    val loc = stop.location ?: return
    here ?: return
    val metres = TripRoute.metres(here, loc)
    val color = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (metres <= 4000) {
            val route = metres * 1.3
            val minutes = maxOf(1, (route / 1.33 / 60).roundToInt())
            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = color, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.walk, minutes, formatDistance(route)), style = MaterialTheme.typography.labelLarge, color = color)
        } else {
            Icon(Icons.Filled.NearMe, null, tint = color, modifier = Modifier.size(16.dp))
            Text(formatDistance(metres), style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}

/**
 * A list's bottom padding: [base] plus the part of the half-open sheet that is
 * below the screen, so the list can scroll its last items into view. Read
 * while measuring, so dragging the sheet doesn't recompose the list.
 */
internal class SheetListPadding(
    private val base: Dp,
    private val density: Density,
    private val hiddenPx: () -> Float,
) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = 0.dp
    override fun calculateTopPadding() = 0.dp
    override fun calculateRightPadding(layoutDirection: LayoutDirection) = 0.dp
    override fun calculateBottomPadding(): Dp = base + with(density) { hiddenPx().coerceAtLeast(0f).toDp() }
}

/** The height of a stop in the trip sheet. */
private val STOP_ROW = 54.dp

/** The trip sheet at its smallest: handle (48), header (56), two stops and a little room. */
val SMALL_SHEET = 48.dp + 56.dp + STOP_ROW * 2 + 8.dp

/**
 * The focused vehicle's trip: header, disruptions and the stop timeline. With
 * the sheet at its smallest, the timeline gives way to two stops: the one the
 * vehicle is at (or just left) and the next.
 */
@Composable
fun TripSheetContent(session: FocusSession, sheet: MapSheetState, onClose: () -> Unit, onToggleFollow: () -> Unit) {
    val trip = session.trip
    val ref = session.ref
    val line = trip?.line ?: ref.line
    val now = session.now
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val listPadding = remember(density, sheet) { SheetListPadding(24.dp, density) { sheet.hiddenPx } }
    val isSmall by remember(sheet) { derivedStateOf { sheet.openness == 0f } }
    val showsPair by remember(sheet) { derivedStateOf { sheet.openness < 0.5f } }
    var scrolled by remember(ref.id) { mutableStateOf(false) }

    val stops = trip?.stopovers.orEmpty()
    val progress = remember(trip, now) { stops.progress(now) }
    val firstUnpassed = progress?.firstUnpassed(stops.size) ?: 0
    val vehicleAt = progress?.currentOrNext
    val notices = remember(trip) {
        trip?.remarks.orEmpty().filter { it.isWarning }.map { Disruption(it, listOf(trip!!.line)) }
    }
    val headerItems = if (notices.isEmpty()) 0 else 1

    // Scroll once to your stop, else where the vehicle is.
    LaunchedEffect(trip?.id) {
        if (scrolled || trip == null) return@LaunchedEffect
        val target = stops.indexOfFirst { it.stop.id == ref.stopId }.takeIf { it >= 0 }
            ?: vehicleAt ?: (stops.size - 1)
        listState.scrollToItem(maxOf(0, headerItems + target - 1))
        scrolled = true
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LineBadge(line)
            Column(Modifier.weight(1f)) {
                Text(
                    (trip?.direction ?: ref.direction)?.let(::displayName) ?: "—",
                    style = dot(20, tracking = 0.4f),
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000),
                )
                if (trip?.cancelled == true) {
                    Text(stringResource(R.string.cancelled), style = MaterialTheme.typography.labelLarge, color = transit.veryLate)
                }
            }
            if (session.isLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            IconToggleButton(checked = session.following, onCheckedChange = { onToggleFollow() }) {
                if (session.following) {
                    Icon(Icons.Filled.MyLocation, stringResource(R.string.show_route), tint = MaterialTheme.colorScheme.primary)
                } else {
                    Icon(Icons.Outlined.Route, stringResource(R.string.follow_vehicle))
                }
            }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
        }

        when {
            trip != null -> Box(Modifier.fillMaxSize()) {
                // while dragged between small and half open, one fades into the other
                if (showsPair) {
                    val pair = remember(trip, progress) { stops.around(progress) }
                    if (pair != null) {
                        StopPairView(stops, pair, line, ref.stopId, Modifier.graphicsLayer { alpha = 1f - sheet.openness * 2 })
                    }
                }
                if (isSmall) return@Box
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = sheet.openness * 2 - 1f },
                    contentPadding = listPadding,
                ) {
                    if (notices.isNotEmpty()) {
                        item(key = "notices") { DisruptionCard(notices, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                    }
                    itemsIndexed(stops, key = { i, _ -> i }) { i, s ->
                        StopoverRow(
                            stopover = s,
                            line = line,
                            isFirst = i == 0,
                            isLast = i == stops.lastIndex,
                            isPast = i < firstUnpassed,
                            isNext = i == vehicleAt,
                            isYours = s.stop.id == ref.stopId,
                        )
                    }
                    item(key = "footer") {
                        Text(
                            stringResource(R.string.trip_footer),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            session.error != null -> Row(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.CloudOff, null, tint = transit.late)
                Text(errorMessage(session.error!!), color = transit.late, style = MaterialTheme.typography.bodyMedium)
            }
            else -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}

private val VEHICLE_DOT = 26.dp

/** The vehicle on the stop track. */
@Composable
private fun VehicleDot(line: Line, modifier: Modifier = Modifier) {
    Box(
        modifier.size(VEHICLE_DOT).background(line.badgeColors.second, CircleShape).border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(productIcon(line.product), null, tint = Color.White, modifier = Modifier.size(15.dp))
    }
}

/** Two stops as in the timeline, with the vehicle on the track between them. */
@Composable
private fun StopPairView(stops: List<Stopover>, pair: StopPair, line: Line, yourStop: String?, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(pair.fraction.toFloat(), tween(1000, easing = LinearEasing), label = "vehicle")
    Box(modifier.fillMaxWidth()) {
        Column {
            listOfNotNull(pair.top, pair.bottom).forEach { i ->
                StopoverRow(
                    stopover = stops[i],
                    line = line,
                    isFirst = i == 0,
                    isLast = i == stops.lastIndex,
                    isPast = i == pair.top && pair.topPassed,
                    isNext = false,
                    isYours = stops[i].stop.id == yourStop,
                )
            }
        }
        // on the rows' dots: their padding, time column, gap and half the track
        val x = 16.dp + timeColumnWidth() + 12.dp + 14.dp
        VehicleDot(
            line,
            Modifier.offset {
                IntOffset(
                    (x - VEHICLE_DOT / 2).roundToPx(),
                    ((STOP_ROW - VEHICLE_DOT) / 2 + STOP_ROW * fraction).roundToPx(),
                )
            },
        )
        if (pair.arrived) {
            Text(
                stringResource(R.string.arrived),
                style = MaterialTheme.typography.labelMedium,
                color = line.badgeColors.first,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
                    .background(line.badgeColors.second, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

/** Room for "10:49 AM", growing with the system font size. */
@Composable
internal fun timeColumnWidth(): Dp = 60.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/** A live time coloured by its delay, with the planned one struck through below it. */
@Composable
internal fun ExpectedTime(expected: Instant?, planned: Instant?, delay: Int, alignment: Alignment.Horizontal, modifier: Modifier = Modifier) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    Column(modifier, horizontalAlignment = alignment) {
        if (expected != null) {
            Text(
                clock(expected),
                // "10:49 AM" needs smaller text than "10:49" to fit on one line
                style = if (is24Hour) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
                fontWeight = if (delay == 0) FontWeight.Medium else FontWeight.Bold,
                color = when {
                    delay >= 5 -> transit.veryLate
                    delay > 0 -> transit.late
                    delay < 0 -> transit.early
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
        if (delay != 0 && planned != null) {
            Text(
                clock(planned),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false,
                textDecoration = TextDecoration.LineThrough,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One stop on the trip timeline: time (+delay), the line's track with a dot or the vehicle, name and platform. */
@Composable
private fun StopoverRow(
    stopover: Stopover,
    line: Line,
    isFirst: Boolean,
    isLast: Boolean,
    isPast: Boolean,
    isNext: Boolean,
    isYours: Boolean,
) {
    val tint = line.badgeColors.second
    val surface = MaterialTheme.colorScheme.surface
    Row(
        Modifier.fillMaxWidth().height(STOP_ROW).alpha(if (isPast) 0.45f else 1f).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExpectedTime(
            expected = if (stopover.cancelled) stopover.plannedTime else stopover.time,
            planned = stopover.plannedTime,
            delay = if (stopover.cancelled) 0 else stopover.delayMinutes,
            alignment = Alignment.End,
            modifier = Modifier.width(timeColumnWidth()),
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                val w = 4.dp.toPx()
                if (!isFirst) drawLine(tint, Offset(x, 0f), Offset(x, size.height / 2), w)
                if (!isLast) drawLine(tint, Offset(x, size.height / 2), Offset(x, size.height), w)
            }
            if (isNext) {
                VehicleDot(line)
            } else {
                Box(
                    Modifier
                        .size(if (isYours) 16.dp else 12.dp)
                        .background(if (isYours) Color(0xFFF0D722) else surface, CircleShape)
                        .border(3.dp, tint, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                displayName(stopover.stop.name),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isYours) FontWeight.Bold else FontWeight.Normal,
                color = if (isYours) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (stopover.cancelled) TextDecoration.LineThrough else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (stopover.cancelled) {
                Text(stringResource(R.string.stop_cancelled), style = MaterialTheme.typography.labelSmall, color = transit.veryLate)
            } else {
                platformLabel(stopover.platform)?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The radar's status pill at the top of the map. */
@Composable
fun RadarStatus(count: Int, loading: Boolean, tooZoomedOut: Boolean, error: Throwable?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, shadowElevation = 3.dp, tonalElevation = 3.dp, modifier = modifier) {
        Row(
            Modifier.padding(start = 16.dp, end = if (error != null) 4.dp else 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            val text = when {
                tooZoomedOut -> stringResource(R.string.radar_zoom_in)
                error != null -> errorMessage(error)
                loading && count == 0 -> stringResource(R.string.radar_loading)
                else -> pluralStringResource(R.plurals.radar_count, count, count)
            }
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
            if (error != null && !tooZoomedOut) {
                IconButton(onClick = onRetry, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Refresh, stringResource(R.string.try_again), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

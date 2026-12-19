package com.mohitkyadav.whybvg.map

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TransferWithinAStation
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Journey
import com.mohitkyadav.whybvg.core.JourneyTime
import com.mohitkyadav.whybvg.core.Leg
import com.mohitkyadav.whybvg.core.LocationProvider
import com.mohitkyadav.whybvg.core.Place
import com.mohitkyadav.whybvg.core.TripRef
import com.mohitkyadav.whybvg.core.displayName
import com.mohitkyadav.whybvg.core.minutesBetween
import com.mohitkyadav.whybvg.ui.DisruptionCard
import com.mohitkyadav.whybvg.ui.LineBadge
import com.mohitkyadav.whybvg.ui.PlaceField
import com.mohitkyadav.whybvg.ui.TripPlanner
import com.mohitkyadav.whybvg.ui.badgeColors
import com.mohitkyadav.whybvg.ui.clock
import com.mohitkyadav.whybvg.ui.dot
import com.mohitkyadav.whybvg.ui.errorMessage
import com.mohitkyadav.whybvg.ui.formatDistance
import com.mohitkyadav.whybvg.ui.placeTitle
import com.mohitkyadav.whybvg.ui.platformLabel
import com.mohitkyadav.whybvg.ui.rememberNow
import com.mohitkyadav.whybvg.ui.transit
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/**
 * The trip planner's sheet over the map: start, destination and time on top,
 * then the connections. Tapping one shows its steps (and draws it on the
 * map); tapping a ride in the steps opens it live.
 */
@Composable
fun PlanSheetContent(
    planner: TripPlanner,
    here: Coordinate?,
    locate: suspend () -> Coordinate?,
    sheet: MapSheetState,
    onEdit: (PlaceField) -> Unit,
    onOpenRide: (TripRef) -> Unit,
    onClose: () -> Unit,
) {
    val query = planner.query ?: return
    val density = LocalDensity.current
    val padding = remember(density, sheet) { SheetListPadding(24.dp, density) { sheet.hiddenPx } }
    val list = rememberLazyListState() // kept while a connection's steps are open
    val now = rememberNow()
    val journey = planner.journeys.firstOrNull { it.id == planner.open }
    val walk = planner.walk
    when {
        journey != null -> JourneyDetail(journey, query.to, padding, onBack = { planner.open = null }, onOpenRide, onClose)
        planner.open == TripPlanner.WALK && walk != null ->
            WalkDetail(walk, query.to, padding, onBack = { planner.open = null }, onClose)
        else -> Column(Modifier.fillMaxWidth().fillMaxHeight()) {
            PlanHeader(planner, query, locate, onClose) // stays put, so ✕ is always there
            LazyColumn(
                Modifier.fillMaxWidth(),
                state = list,
                contentPadding = padding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "ends") { Endpoints(planner, query, here, onEdit) }
                results(planner, locate, now)
            }
        }
    }
}

// Start, destination, time

/** When to travel, plan again, close. */
@Composable
private fun PlanHeader(planner: TripPlanner, query: TripPlanner.Query, locate: suspend () -> Coordinate?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TimeChips(query.time, planner::setTime, Modifier.weight(1f))
        IconButton(onClick = { scope.launch { planner.plan(locate) } }) {
            Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
        }
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
    }
}

/** Start and destination, with the button that swaps them. */
@Composable
private fun Endpoints(planner: TripPlanner, query: TripPlanner.Query, here: Coordinate?, onEdit: (PlaceField) -> Unit) {
    PlanCard(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Endpoint(PlaceField.FROM, query.from, onEdit)
                HorizontalDivider(Modifier.padding(start = 52.dp))
                Endpoint(PlaceField.TO, query.to, onEdit)
            }
            IconButton(onClick = { planner.swap(here) }, modifier = Modifier.padding(horizontal = 4.dp)) {
                Icon(Icons.Filled.SwapVert, stringResource(R.string.swap_ends))
            }
        }
    }
}

@Composable
private fun PlanCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    if (onClick == null) {
        Card(modifier.fillMaxWidth(), colors = colors) { content() }
    } else {
        Card(onClick, modifier.fillMaxWidth(), colors = colors) { content() }
    }
}

/** From / To; tap to change. */
@Composable
private fun Endpoint(field: PlaceField, place: Place?, onEdit: (PlaceField) -> Unit) {
    val isHere = place == null || place.kind == Place.Kind.HERE
    val label = stringResource(if (field == PlaceField.FROM) R.string.plan_from else R.string.plan_to)
    val title = placeTitle(place)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onEdit(field) }
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            // read once, as "From: My location"
            .clearAndSetSemantics { contentDescription = "$label: $title" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            when {
                isHere -> Icons.Filled.MyLocation
                field == PlaceField.TO -> Icons.Filled.Place
                else -> Icons.Filled.TripOrigin
            },
            contentDescription = null,
            tint = if (field == PlaceField.TO) DESTINATION else START,
            modifier = Modifier.size(20.dp),
        )
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val START = Color(0xFF2E7DF6)
private val DESTINATION = Color(0xFFE5392F)

/** What the open dialog sets. */
private enum class Picking { DEPARTURE, ARRIVAL, DATE, TIME }

/** When to travel: now, depart at or arrive by, with the day and time to change. */
@Composable
private fun TimeChips(time: JourneyTime, onChange: (JourneyTime) -> Unit, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    val zone = ZoneId.systemDefault()
    val at = time.at?.atZone(zone)

    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            AssistChip(
                onClick = { menu = true },
                label = {
                    Text(
                        stringResource(
                            when (time) {
                                JourneyTime.Now -> R.string.leave_now
                                is JourneyTime.Departure -> R.string.depart_at
                                is JourneyTime.Arrival -> R.string.arrive_by
                            },
                        ),
                    )
                },
                // with a day and time next to it there's no room for the clock
                leadingIcon = if (at == null) {
                    { Icon(Icons.Filled.Schedule, null, Modifier.size(18.dp)) }
                } else {
                    null
                },
                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp)) },
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.leave_now)) }, onClick = {
                    menu = false
                    onChange(JourneyTime.Now)
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.depart_at) + "…") }, onClick = {
                    menu = false
                    if (time.at == null) picking = Picking.DEPARTURE else onChange(JourneyTime.Departure(time.at!!))
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.arrive_by) + "…") }, onClick = {
                    menu = false
                    if (time.at == null) picking = Picking.ARRIVAL else onChange(JourneyTime.Arrival(time.at!!))
                })
            }
        }
        if (at != null) {
            AssistChip(onClick = { picking = Picking.DATE }, label = { Text(dayLabel(at)) })
            AssistChip(onClick = { picking = Picking.TIME }, label = { Text(clock(at.toInstant())) })
        }
    }

    fun set(to: ZonedDateTime, arrival: Boolean) {
        picking = null
        onChange(if (arrival) JourneyTime.Arrival(to.toInstant()) else JourneyTime.Departure(to.toInstant()))
    }
    val dismiss = { picking = null }
    when (val p = picking) {
        null -> Unit
        Picking.DEPARTURE, Picking.ARRIVAL -> {
            val now = remember { ZonedDateTime.now(zone) }
            val start = if (p == Picking.ARRIVAL) now.plusMinutes(30) else now
            TimeDialog(start.toLocalTime(), dismiss) { set(nextAt(it, now), arrival = p == Picking.ARRIVAL) }
        }
        Picking.TIME -> at?.let { current ->
            TimeDialog(current.toLocalTime(), dismiss) { set(current.with(it), time is JourneyTime.Arrival) }
        }
        Picking.DATE -> at?.let { current ->
            DateDialog(current.toLocalDate(), dismiss) { set(current.with(it), time is JourneyTime.Arrival) }
        }
    }
}

/** The next time it's [time]: today, or tomorrow when that has passed. */
internal fun nextAt(time: LocalTime, now: ZonedDateTime): ZonedDateTime {
    val today = now.with(time)
    return if (today.isBefore(now.minusMinutes(1))) today.plusDays(1) else today
}

/** "Today", "Tomorrow", else "Sat, 20 Dec". */
@Composable
private fun dayLabel(day: ZonedDateTime): String {
    val away = LocalDate.now(day.zone).until(day.toLocalDate()).let { if (it.years == 0 && it.months == 0) it.days else Int.MAX_VALUE }
    if (away in 0..1) {
        return DateUtils.getRelativeTimeSpanString(
            day.toInstant().toEpochMilli(), System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS,
        ).toString()
    }
    val locale = LocalContext.current.resources.configuration.locales[0]
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale).format(day)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        text = { TimePicker(state) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // the date picker counts in UTC days
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = remember {
            object : SelectableDates {
                private val today = LocalDate.now()
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)
                override fun isSelectableYear(year: Int) = year in today.year..today.year + 1
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val day = state.selectedDateMillis
                if (day == null) onDismiss() else onPick(Instant.ofEpochMilli(day).atZone(ZoneOffset.UTC).toLocalDate())
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) { DatePicker(state) }
}

// Connections

private fun LazyListScope.results(planner: TripPlanner, locate: suspend () -> Coordinate?, now: State<Instant>) {
    val walk = planner.walk
    if (walk != null) item(key = "walk") { WalkCard(walk) { planner.open = TripPlanner.WALK } }
    when (planner.phase) {
        TripPlanner.Phase.LOADING -> item(key = "loading") {
            Column(
                Modifier.fillMaxWidth().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Text(
                    stringResource(R.string.finding_connections),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TripPlanner.Phase.FAILED -> item(key = "failed") {
            val scope = rememberCoroutineScope()
            val error = planner.error
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Warning(
                    if (error is LocationProvider.Unavailable) stringResource(R.string.no_start) else errorMessage(error ?: Exception()),
                    icon = Icons.Outlined.CloudOff,
                )
                FilledTonalButton(onClick = { scope.launch { planner.plan(locate) } }) { Text(stringResource(R.string.try_again)) }
            }
        }
        TripPlanner.Phase.LOADED -> {
            items(planner.journeys, key = { it.id }) { journey ->
                JourneyCard(journey, now) { planner.open = journey.id }
            }
            if (planner.journeys.isEmpty() && walk == null) item(key = "none") {
                Text(
                    stringResource(R.string.no_connections),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
            if (planner.canLoadLater) item(key = "later") { LaterButton(planner) }
        }
    }
}

@Composable
private fun LaterButton(planner: TripPlanner) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        planner.moreError?.let { Warning(errorMessage(it), Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            if (planner.isLoadingMore) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = { scope.launch { planner.loadLater() } }) { Text(stringResource(R.string.later_connections)) }
            }
        }
    }
}

@Composable
private fun Warning(text: String, modifier: Modifier = Modifier, color: Color = transit.late, icon: ImageVector = Icons.Filled.Warning) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** One connection in the list: when to leave, how long, the rides in order. */
@Composable
private fun JourneyCard(journey: Journey, now: State<Instant>, onClick: () -> Unit) {
    // only redraws when the minute changes
    val inMinutes by remember(journey) { derivedStateOf { minutesBetween(now.value, journey.departure) } }
    val isGone = (inMinutes ?: 0) < -1
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    PlanCard(Modifier.padding(horizontal = 16.dp).alpha(if (isGone) 0.55f else 1f), onClick) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    leaveText(journey, inMinutes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isGone) muted else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                journey.minutes?.let { Text(durationText(it), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val style = MaterialTheme.typography.bodySmall
                val from = journey.departure
                val to = journey.arrival
                if (from != null && to != null) Text("${clock(from)} → ${clock(to)}", style = style, color = muted)
                val delay = journey.rides.firstOrNull()?.departureDelayMinutes ?: 0
                if (delay != 0) {
                    Text(if (delay > 0) "+$delay" else "$delay", style = style, fontWeight = FontWeight.Bold, color = delayColor(delay))
                }
                Text("· " + changesText(journey), style = style, color = muted)
            }
            LegStrip(journey.legs.filter { it.isWorthShowing })
            val notices = journey.notices.size
            when {
                journey.isCancelled -> Warning(stringResource(R.string.ride_cancelled), color = transit.veryLate)
                journey.changeAtRisk -> Warning(stringResource(R.string.change_at_risk))
                notices > 0 -> Warning(pluralStringResource(R.plurals.service_updates, notices, notices))
            }
        }
    }
}

/** "Leave in 4 min" (starting with a walk) or "Departs in 4 min". */
@Composable
private fun leaveText(journey: Journey, inMinutes: Int?): String {
    val walk = journey.startsWithWalk
    val departure = journey.departure
    if (inMinutes == null || departure == null) return "—"
    if (inMinutes < -1) return stringResource(R.string.departure_gone)
    if (inMinutes <= 0) return stringResource(if (walk) R.string.walk_now else R.string.departs_now)
    if (inMinutes < 60) return stringResource(if (walk) R.string.walk_in else R.string.departs_in, inMinutes)
    val zone = ZoneId.systemDefault()
    val locale = LocalContext.current.resources.configuration.locales[0]
    val day = departure.atZone(zone)
    val time = clock(departure).let {
        if (day.toLocalDate() == LocalDate.now(zone)) it else DateTimeFormatter.ofPattern("EEE", locale).format(day) + " " + it
    }
    return stringResource(if (walk) R.string.walk_at else R.string.departs_at, time)
}

@Composable
private fun changesText(journey: Journey): String =
    if (journey.changes == 0) stringResource(R.string.no_change) else pluralStringResource(R.plurals.changes, journey.changes, journey.changes)

/** "1 h 5 min" from 65 minutes; "12 min" under an hour. */
@Composable
private fun durationText(minutes: Int): String =
    if (minutes < 60) stringResource(R.string.minutes_short, minutes) else stringResource(R.string.hours_minutes, minutes / 60, minutes % 60)

@Composable
private fun delayColor(delay: Int): Color = when {
    delay >= 5 -> transit.veryLate
    delay > 0 -> transit.late
    else -> transit.early
}

/** The parts of a connection in order: 🚶 3 › [M6] › 🚶 6, wrapping when they don't fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegStrip(legs: List<Leg>) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        legs.forEachIndexed { i, leg ->
            // each part with the › before it, so a line never ends on a ›
            Row(
                Modifier.align(Alignment.CenterVertically),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (i > 0) Icon(Icons.Filled.ChevronRight, null, tint = muted, modifier = Modifier.size(14.dp))
                val line = leg.line
                if (leg.isWalk || line == null) {
                    Icon(Icons.AutoMirrored.Filled.DirectionsWalk, stringResource(R.string.walk_title), tint = muted, modifier = Modifier.size(16.dp))
                    Text("${leg.minutes}", style = MaterialTheme.typography.labelMedium, color = muted)
                } else {
                    LineBadge(line, compact = true)
                }
            }
        }
    }
}

/** The walk, when the destination is close. */
@Composable
private fun WalkCard(walk: TripPlanner.Walk, onClick: () -> Unit) {
    PlanCard(Modifier.padding(horizontal = 16.dp), onClick) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.walk_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "≈ " + formatDistance(walk.metres),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text("≈ " + durationText(walk.minutes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

// Steps

@Composable
private fun DetailHeader(title: String, onBack: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
    }
}

/** A connection step by step: walks, rides (tap one to follow it live on the map) with their stops, and changes. */
@Composable
private fun JourneyDetail(
    journey: Journey,
    to: Place,
    padding: PaddingValues,
    onBack: () -> Unit,
    onOpenRide: (TripRef) -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        val from = journey.departure
        val until = journey.arrival
        DetailHeader(if (from != null && until != null) "${clock(from)} → ${clock(until)}" else "—", onBack, onClose)
        LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item(key = "summary") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(placeTitle(to), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2)
                    Text(
                        listOfNotNull(journey.minutes?.let { durationText(it) }, changesText(journey)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (journey.isCancelled) {
                        Warning(stringResource(R.string.ride_cancelled_long), color = transit.veryLate)
                    } else if (journey.changeAtRisk) {
                        Warning(stringResource(R.string.change_at_risk_long))
                    }
                }
            }
            val notices = journey.notices
            if (notices.isNotEmpty()) item(key = "notices") { DisruptionCard(notices, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            itemsIndexed(journey.legs, key = { i, _ -> i }) { i, leg ->
                val before = journey.legs.getOrNull(i - 1)
                when {
                    !leg.isWorthShowing -> Unit
                    leg.isWalk -> WalkStep(leg, if (i == journey.legs.lastIndex) placeTitle(to) else displayName(leg.destination.label))
                    else -> Column {
                        if (before != null && !before.isWalk) ChangeStep(before, leg)
                        RideStep(leg, onOpenRide)
                    }
                }
            }
            item(key = "footer") { Footer(stringResource(R.string.trip_footer)) }
        }
    }
}

@Composable
private fun Footer(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

@Composable
private fun WalkStep(leg: Leg, to: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column {
            val metres = leg.distance
            Text(
                if (metres == null) stringResource(R.string.walk_title) + " · " + durationText(leg.minutes) else stringResource(R.string.walk, leg.minutes, formatDistance(metres.toDouble())),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(R.string.walk_to, to),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
    }
}

/** A change between two rides at the same stop, with the time there is for it. */
@Composable
private fun ChangeStep(before: Leg, after: Leg) {
    val color = if (after.reachable == false) transit.late else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.Filled.TransferWithinAStation, null, tint = color)
        Text(
            stringResource(R.string.change_here, minutesBetween(before.arrivalTime, after.departureTime) ?: 0),
            style = MaterialTheme.typography.bodyLarge,
            color = color,
        )
    }
}

/**
 * One ride: where you get on (time, stop, platform), the line and its
 * direction (tap: follow it live on the map), the stops in between (tap to
 * show), and where you get off.
 */
@Composable
private fun RideStep(leg: Leg, onOpenRide: (TripRef) -> Unit) {
    val line = leg.line ?: return
    val tint = line.badgeColors.second
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var showStops by rememberSaveable(leg.tripId) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .drawBehind {
                val w = 5.dp.toPx()
                drawRoundRect(tint, Offset.Zero, Size(w, size.height), CornerRadius(w / 2))
            }
            .padding(start = 16.dp)
            .animateContentSize(),
    ) {
        StopLine(leg.departureTime, leg.plannedDeparture, leg.departureDelayMinutes, leg.origin.label, leg.platformOn, leg.cancelled)

        val ref = leg.tripRef
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = ref != null, onClickLabel = stringResource(R.string.follow_ride), role = Role.Button) { ref?.let(onOpenRide) }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LineBadge(line)
            Text(
                leg.direction?.let(::displayName) ?: "—",
                style = dot(20, tracking = 0.4f),
                maxLines = 1,
                modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000),
            )
            if (ref != null) Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
        if (leg.cancelled) {
            Warning(stringResource(R.string.cancelled), Modifier.padding(bottom = 8.dp), color = transit.veryLate)
        } else if (leg.reachable == false) {
            Warning(stringResource(R.string.not_reachable), Modifier.padding(bottom = 8.dp))
        }

        val between = leg.stopsBetween
        val turn by animateFloatAsState(if (showStops) 180f else 0f, label = "chevron")
        Row(
            Modifier
                .clickable(enabled = between.isNotEmpty(), role = Role.Button) { showStops = !showStops }
                .heightIn(min = if (between.isEmpty()) 28.dp else 40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (between.isEmpty()) {
                    stringResource(R.string.no_stops_between, leg.minutes)
                } else {
                    pluralStringResource(R.plurals.stops_between, between.size, between.size, leg.minutes)
                },
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            if (between.isNotEmpty()) Icon(Icons.Filled.ExpandMore, null, tint = muted, modifier = Modifier.size(18.dp).rotate(turn))
        }
        if (showStops) {
            between.forEach { s ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.time?.let { clock(it) }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        maxLines = 1,
                        modifier = Modifier.width(timeColumnWidth()),
                    )
                    Text(
                        displayName(s.stop.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                        textDecoration = if (s.cancelled) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.padding(bottom = 6.dp))
        }

        StopLine(leg.arrivalTime, leg.plannedArrival, leg.arrivalDelayMinutes, leg.destination.label, leg.platformOff, leg.cancelled)
    }
}

/** "17:27  U Alexanderplatz  Pl. 2", the time coloured by its delay with the planned one struck through. */
@Composable
private fun StopLine(time: Instant?, planned: Instant?, delay: Int, name: String, platform: String?, cancelled: Boolean) {
    Row(verticalAlignment = Alignment.Top) {
        ExpectedTime(
            expected = if (cancelled) planned else time,
            planned = planned,
            delay = if (cancelled) 0 else delay,
            alignment = Alignment.Start,
            modifier = Modifier.width(timeColumnWidth()).padding(top = 2.dp),
        )
        Text(
            displayName(name),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        platformLabel(platform)?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 4.dp),
            )
        }
    }
}

/** The walk, when that's the plan. */
@Composable
private fun WalkDetail(walk: TripPlanner.Walk, to: Place, padding: PaddingValues, onBack: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        DetailHeader(stringResource(R.string.walk_title), onBack, onClose)
        LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(placeTitle(to), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val color = MaterialTheme.colorScheme.primary
                        Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = color, modifier = Modifier.size(18.dp))
                        Text(
                            "≈ " + stringResource(R.string.walk, walk.minutes, formatDistance(walk.metres)),
                            style = MaterialTheme.typography.titleSmall,
                            color = color,
                        )
                    }
                }
            }
            item { Footer(stringResource(R.string.walk_estimate)) }
        }
    }
}

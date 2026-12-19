package com.mohitkyadav.whybvg.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Departure
import com.mohitkyadav.whybvg.core.DepartureBoards
import com.mohitkyadav.whybvg.core.DepartureBoards.Board
import com.mohitkyadav.whybvg.core.Disruption
import com.mohitkyadav.whybvg.core.TripRef
import com.mohitkyadav.whybvg.core.TripRoute
import com.mohitkyadav.whybvg.core.displayName
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Stop boards as Material cards in a pull-to-refresh list. Each card's
 * header toggles it open/closed (opening loads it on demand).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardList(
    boards: List<Board>,
    here: Coordinate?,
    lastUpdated: Instant?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onToggle: (String) -> Unit,
    onOpenTrip: (TripRef) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    bottomPadding: androidx.compose.ui.unit.Dp = 16.dp,
    trailing: LazyListScope.() -> Unit = {},
) {
    val now = rememberNow()
    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(boards, key = { it.id }) { board ->
                BoardCard(board, here, now, onToggle = { onToggle(board.id) }, onOpenTrip = onOpenTrip)
            }
            trailing()
            item(key = "footer") { BoardFooter(lastUpdated, now) }
        }
    }
}

@Composable
fun BoardCard(
    board: Board,
    here: Coordinate?,
    now: State<Instant>,
    onToggle: () -> Unit,
    onOpenTrip: (TripRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        BoardHeader(board, here, onToggle)
        if (board.isExpanded) {
            BoardBody(board, now, onOpenTrip)
        }
    }
}

@Composable
private fun BoardHeader(board: Board, here: Coordinate?, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(if (board.isExpanded) 180f else 0f, label = "chevron")
    val hint = stringResource(if (board.isExpanded) R.string.hide_departures else R.string.show_departures)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .semantics { contentDescription = hint }
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                displayName(board.stop.name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000),
            )
            val metres = distanceTo(board, here)
            if (metres != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.NearMe, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                    Text(
                        formatDistance(metres),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        // on their own line, so every name starts at the same edge however
        // many logos a stop has
        Row(verticalAlignment = Alignment.CenterVertically) {
            StopLogos(board.stop)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (board.isLoading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(rotation),
                    )
                }
            }
        }
    }
}

/** Live distance from [here] when the stop's place is known, else the lookup's. */
fun distanceTo(board: Board, here: Coordinate?): Double? {
    val loc = board.stop.location
    if (here != null && loc != null) return TripRoute.metres(here, loc)
    return board.stop.distance?.toDouble()
}

/** A board's contents: disruptions, notices, then the departures (or loading/error). */
@Composable
fun BoardBody(board: Board, now: State<Instant>, onOpenTrip: ((TripRef) -> Unit)?) {
    val departures = board.departures
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        when {
            departures != null -> {
                val t = now.value
                val notices = remember(departures) { Disruption.collect(departures, Instant.now()) }
                if (notices.isNotEmpty()) DisruptionCard(notices, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                if (board.isScheduled) {
                    if (board.isLoading) FetchingNotice() else OfflineNotice(board.timetableFrom)
                }
                val outdated = board.isOutdated(t)
                if (outdated) OutdatedNotice(board.loadedAt!!, t)
                val groups = DepartureBoards.upcoming(departures, t, board.coveredUntil, board.isScheduled)
                if (groups.isEmpty()) {
                    if (!outdated) NoDepartures(board, t)
                } else {
                    groups.forEachIndexed { i, g ->
                        // starts at the direction: row padding + badge + gap
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp + departureBadgeSize().width + 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        val ref = TripRef(g.lead.tripId, g.lead.line, g.lead.direction, board.stop.id)
                        DepartureRow(
                            departure = g.lead,
                            next = g.next,
                            now = t,
                            scheduled = board.isScheduled,
                            // a saved timetable's row has no live trip to show
                            onClick = onOpenTrip?.takeIf { !g.lead.isTimetable }?.let { open -> { open(ref) } },
                        )
                    }
                }
            }
            board.error != null -> Notice(
                icon = Icons.Outlined.CloudOff,
                title = errorMessage(board.error),
                body = stringResource(R.string.pull_to_retry),
                color = transit.late,
            )
            else -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
        }
    }
}

@Composable
private fun NoDepartures(board: Board, now: Instant) {
    val until = board.coveredUntil
    val window = DepartureBoards.WINDOW_MINUTES
    val text = if (until != null && until.isBefore(now.plusSeconds(window * 60L - 60))) {
        stringResource(R.string.no_departures_before, clock(until))
    } else {
        stringResource(R.string.no_departures, window)
    }
    Notice(icon = Icons.Outlined.Bedtime, title = text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun OutdatedNotice(loadedAt: Instant, now: Instant) {
    val minutes = maxOf(1L, (now.epochSecond - loadedAt.epochSecond) / 60).toInt()
    Notice(
        icon = Icons.Outlined.History,
        title = stringResource(R.string.updated_ago_pull, minutes),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** [timetableFrom]: when the timetable on show was saved; null: it's the last live data. */
@Composable
private fun OfflineNotice(timetableFrom: Instant?) {
    Notice(
        icon = Icons.Outlined.CloudOff,
        title = stringResource(if (timetableFrom != null) R.string.offline_timetable_title else R.string.offline_title),
        body = if (timetableFrom != null) {
            stringResource(R.string.offline_timetable_body, shortDay(timetableFrom))
        } else {
            stringResource(R.string.offline_body)
        },
        color = transit.late,
    )
}

/** The saved timetable is on show until live data arrives. */
@Composable
private fun FetchingNotice() {
    Notice(
        icon = Icons.Outlined.Schedule,
        title = stringResource(R.string.fetching_live),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Notice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    color: androidx.compose.ui.graphics.Color,
    body: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = color)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One departure: line badge, direction, planned time/delay/platform, countdown. */
@Composable
fun DepartureRow(
    departure: Departure,
    next: Departure?,
    now: Instant,
    scheduled: Boolean,
    onClick: (() -> Unit)?,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DepartureBadge(departure.line)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                departure.direction?.let(::displayName) ?: "—",
                style = dot(17, tracking = 0.4f),
                maxLines = 1,
                textDecoration = if (departure.cancelled) TextDecoration.LineThrough else null,
                modifier = Modifier
                    .alpha(if (departure.cancelled) 0.6f else 1f)
                    .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                departure.plannedWhen?.let {
                    Text(clock(it), style = MaterialTheme.typography.bodySmall, color = muted)
                }
                val d = departure.delayMinutes
                if (!scheduled && !departure.cancelled && d != 0) {
                    Text(
                        if (d > 0) "+$d" else "$d",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            d < 0 -> transit.early
                            d >= 5 -> transit.veryLate
                            else -> transit.late
                        },
                    )
                }
                platformLabel(departure.platform)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!scheduled && departure.warnings.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = stringResource(R.string.disruption),
                        tint = transit.late,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Countdown(departure, now, scheduled)
            val t = next?.time(scheduled)
            if (t != null) {
                val m = Math.round((t.epochSecond - now.epochSecond) / 60.0).toInt()
                if (m > 0) {
                    Text(stringResource(R.string.next_in, m), style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Countdown(departure: Departure, now: Instant, scheduled: Boolean) {
    val time = departure.time(scheduled)
    if (departure.cancelled || time == null) {
        Text(
            stringResource(R.string.cancelled),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = transit.veryLate,
        )
        return
    }
    val minutes = Math.round((time.epochSecond - now.epochSecond) / 60.0).toInt()
    val accent = transit.led
    if (minutes <= 0) {
        // Blinks once a second, like a station board.
        val dim = now.epochSecond % 2 == 1L
        val alpha by animateFloatAsState(if (dim) 0.4f else 1f, label = "blink")
        Text(
            stringResource(R.string.now),
            style = dot(20),
            color = accent,
            modifier = Modifier.alpha(alpha),
        )
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$minutes", style = dot(26), color = accent)
            Spacer(Modifier.width(3.dp))
            Text(
                stringResource(R.string.min_short),
                style = MaterialTheme.typography.labelSmall,
                color = accent.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 5.dp),
            )
        }
    }
}

/** Disruptions collapsed to "⚠ N service updates"; tap to read them. */
@Composable
fun DisruptionCard(notices: List<Disruption>, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Surface(
        color = transit.warningContainer,
        contentColor = transit.onWarningContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.animateContentSize()) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Warning, null, modifier = Modifier.size(18.dp))
                Text(
                    pluralStringResource(R.plurals.service_updates, notices.size, notices.size),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.ExpandMore, null, modifier = Modifier.rotate(rotation))
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    notices.forEach { DisruptionNotice(it) }
                }
            }
        }
    }
}

@Composable
private fun DisruptionNotice(notice: Disruption) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clickable { expanded = !expanded },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            notice.lines.take(4).forEach { LineBadge(it, compact = true) }
            Text(
                notice.remark.title ?: stringResource(R.string.disruption),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        val body = notice.remark.body
        if (body.isNotEmpty()) {
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val until = notice.remark.validUntilInstant
        if (expanded && until != null) {
            val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()).format(until)
            Text(
                stringResource(R.string.valid_until, "$day, ${clock(until)}"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BoardFooter(lastUpdated: Instant?, now: State<Instant>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (lastUpdated != null) {
            val seconds = maxOf(0L, now.value.epochSecond - lastUpdated.epochSecond).toInt()
            val ago = if (seconds < 60) stringResource(R.string.seconds_short, seconds)
            else stringResource(R.string.minutes_short, seconds / 60)
            Text(
                stringResource(R.string.footer, DepartureBoards.WINDOW_MINUTES, ago),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.disclaimer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}

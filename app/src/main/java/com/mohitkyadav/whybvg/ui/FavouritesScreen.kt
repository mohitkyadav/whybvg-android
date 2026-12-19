package com.mohitkyadav.whybvg.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Timetables
import com.mohitkyadav.whybvg.core.TripRef
import com.mohitkyadav.whybvg.core.displayName
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavouritesScreen(model: FavouritesModel, here: Coordinate?, onOpenTrip: (TripRef) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()

    if (adding) {
        StopSearch(
            here = here,
            added = model.stops.map { it.id }.toSet(),
            onPick = { model.add(it); adding = false },
            onClose = { adding = false },
        )
        return
    }

    BackHandler(enabled = editing) { editing = false }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_favourites)) },
                actions = {
                    if (model.stops.isNotEmpty()) {
                        IconButton(onClick = { editing = !editing }) {
                            if (editing) Icon(Icons.Filled.Check, stringResource(R.string.done))
                            else Icon(Icons.Outlined.Edit, stringResource(R.string.edit))
                        }
                    }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            if (model.stops.isNotEmpty() && !editing) {
                ExtendedFloatingActionButton(
                    onClick = { adding = true },
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text(stringResource(R.string.add_stop)) },
                )
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        when {
            model.stops.isEmpty() -> EmptyState(
                icon = Icons.Outlined.StarOutline,
                title = stringResource(R.string.favourites_empty_title),
                message = stringResource(R.string.favourites_empty_body),
                modifier = Modifier.padding(padding),
            ) {
                Button(onClick = { adding = true }) {
                    Icon(Icons.Filled.Add, null, Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.add_stop))
                }
            }
            editing -> EditList(model, Modifier.padding(padding))
            else -> BoardList(
                boards = model.boards.items,
                here = here,
                lastUpdated = model.boards.lastUpdated,
                isRefreshing = model.isRefreshing,
                onRefresh = model::refresh,
                onToggle = model::toggle,
                onOpenTrip = onOpenTrip,
                modifier = Modifier.padding(padding),
                bottomPadding = 96.dp,
            )
        }
    }
}

/** Whether a stop's departures also work offline. */
@Composable
private fun timetableStatus(timetables: Timetables, id: String): String {
    val until = timetables.until(id)
    return when {
        timetables.downloading == id -> stringResource(R.string.timetable_saving)
        until != null -> stringResource(R.string.timetable_until, shortDay(until))
        id in timetables.queue -> stringResource(R.string.timetable_queued)
        else -> stringResource(R.string.timetable_later)
    }
}

/** Reorder by dragging the handle; remove with the bin. */
@Composable
private fun EditList(model: FavouritesModel, modifier: Modifier) {
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to -> model.move(from.index, to.index) }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(model.stops, key = { it.id }) { stop ->
            ReorderableItem(reorder, key = stop.id) { dragging ->
                val elevation by animateDpAsState(if (dragging) 6.dp else 0.dp, label = "drag")
                Surface(shadowElevation = elevation, modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = { Text(displayName(stop.name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (stop.logos.isNotEmpty()) StopLogos(stop)
                                Text(timetableStatus(model.timetables, stop.id), style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        leadingContent = {
                            IconButton(onClick = {}, modifier = Modifier.draggableHandle()) {
                                Icon(Icons.Filled.DragHandle, stringResource(R.string.reorder))
                            }
                        },
                        trailingContent = {
                            IconButton(onClick = { model.remove(stop.id) }) {
                                Icon(Icons.Outlined.Delete, stringResource(R.string.remove), tint = MaterialTheme.colorScheme.error)
                            }
                        },
                        colors = ListItemDefaults.colors(),
                    )
                }
            }
        }
    }
}

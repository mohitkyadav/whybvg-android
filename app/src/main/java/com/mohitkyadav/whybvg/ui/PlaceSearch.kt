package com.mohitkyadav.whybvg.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.BvgClient
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Place
import com.mohitkyadav.whybvg.core.StopCatalog
import com.mohitkyadav.whybvg.core.TripRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Which end of a trip is being chosen. */
enum class PlaceField { FROM, TO }

/** Addresses and places are asked for from this many letters on… */
private const val REMOTE_FROM = 3
/** …once typing pauses this long. */
private const val REMOTE_PAUSE_MS = 450L

/** The API's answer for [query]. */
private data class Remote(
    val query: String? = null,
    val places: List<Place> = emptyList(),
    val error: Throwable? = null,
    val isSearching: Boolean = false,
)

/**
 * Full-screen search for where a trip goes (or starts), typing at once:
 * Berlin stops from the bundled list as you type (no calls), then addresses
 * and places from the API once you pause (1 call). ☆ on a result saves the
 * place; saved places are listed while the field is empty.
 * [onPick] gets null for "My location".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceSearch(
    field: PlaceField,
    here: Coordinate?,
    saved: SavedPlaces,
    onPick: (Place?) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    val trimmed = query.trim()
    val focus = remember { FocusRequester() }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }

    val catalog by produceState<StopCatalog?>(null) { value = StopCatalog.get(context) }
    val stops by produceState(emptyList<StopCatalog.Entry>(), catalog, trimmed, here) {
        val c = catalog
        value = if (c == null || trimmed.isEmpty()) emptyList() else withContext(Dispatchers.Default) { c.search(trimmed, here, limit = 6) }
    }
    var remote by remember { mutableStateOf(Remote()) }
    LaunchedEffect(trimmed) {
        if (trimmed.length < REMOTE_FROM) {
            remote = Remote()
            return@LaunchedEffect
        }
        remote = remote.copy(isSearching = true)
        delay(REMOTE_PAUSE_MS)
        remote = try {
            Remote(trimmed, BvgClient.places(trimmed))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Remote(trimmed, error = e)
        }
    }

    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = { query = it },
                onSearch = { keyboard?.hide() },
                expanded = true,
                onExpandedChange = { if (!it) onClose() },
                placeholder = { Text(stringResource(R.string.place_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                    }
                },
                modifier = Modifier.focusRequester(focus),
            )
        },
        expanded = true,
        onExpandedChange = { if (!it) onClose() },
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            fun results(prefix: String, places: List<Place>) = items(places, key = { prefix + it.id }) { place ->
                PlaceRow(
                    place = place,
                    entry = place.stopId?.let { catalog?.entry(it) },
                    here = here,
                    isSaved = saved.contains(place),
                    onClick = { onPick(place) },
                    onToggleSaved = { saved.toggle(place) },
                )
            }

            if (trimmed.isEmpty()) {
                if (field == PlaceField.FROM) item(key = "here") { HereRow { onPick(null) } }
                section("saved") { stringResource(R.string.saved_places) }
                if (saved.places.isEmpty()) note("saved-empty") { stringResource(R.string.saved_places_empty) }
                results("saved-", saved.places)
                return@LazyColumn
            }

            if (stops.isNotEmpty()) {
                section("stops") { stringResource(R.string.section_stops) }
                results("stop-", stops.mapNotNull { Place.of(it.stop) })
            }
            if (trimmed.length >= REMOTE_FROM) {
                section("places", isLoading = remote.isSearching) { stringResource(R.string.section_places) }
                // stops in the bundled list are already above
                val places = remote.places.filter { it.kind != Place.Kind.STOP || catalog?.entry(it.stopId.orEmpty()) == null }
                results("place-", places.distinctBy { it.id })
                val error = remote.error
                when {
                    remote.isSearching || remote.query != trimmed -> Unit
                    error != null -> note("error", isError = true) { errorMessage(error) }
                    places.isEmpty() -> note("none") { stringResource(R.string.no_places) }
                }
            }
        }
    }
}

private fun LazyListScope.section(key: String, isLoading: Boolean = false, title: @Composable () -> String) = item(key = "section-$key") {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (isLoading) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
    }
}

private fun LazyListScope.note(key: String, isError: Boolean = false, text: @Composable () -> String) = item(key = "note-$key") {
    Text(
        text(),
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) transit.late else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun HereRow(onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.my_location)) },
        leadingContent = { RowIcon(Place.Kind.HERE) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** A result: tap it to go there, ☆ to save it. */
@Composable
private fun PlaceRow(
    place: Place,
    entry: StopCatalog.Entry?,
    here: Coordinate?,
    isSaved: Boolean,
    onClick: () -> Unit,
    onToggleSaved: () -> Unit,
) {
    val view = LocalView.current
    val subtitle = place.subtitle
    val badges = entry?.badges.orEmpty()
    ListItem(
        headlineContent = { Text(place.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = when {
            badges.isNotEmpty() -> {
                { StopBadges(badges) }
            }
            subtitle != null -> {
                { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            else -> null
        },
        leadingContent = { RowIcon(place.kind, badges.firstOrNull()?.product) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (here != null) {
                    Text(formatDistance(TripRoute.metres(here, place.coordinate)), style = MaterialTheme.typography.labelMedium)
                }
                IconToggleButton(checked = isSaved, onCheckedChange = { view.tickToggle(it); onToggleSaved() }) {
                    if (isSaved) {
                        Icon(Icons.Filled.Star, stringResource(R.string.forget_place), tint = MaterialTheme.colorScheme.primary)
                    } else {
                        Icon(Icons.Filled.StarOutline, stringResource(R.string.save_place))
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

@Composable
private fun RowIcon(kind: Place.Kind, product: String? = null) {
    Box(
        Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when (kind) {
                Place.Kind.HERE -> Icons.Filled.MyLocation
                Place.Kind.STOP -> productIcon(product)
                Place.Kind.ADDRESS -> Icons.Filled.Place
                Place.Kind.POI -> Icons.Filled.Apartment
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** What to call a place; where you are in the app's language. */
@Composable
fun placeTitle(place: Place?): String =
    if (place == null || place.kind == Place.Kind.HERE) stringResource(R.string.my_location) else place.title

/** The map's "Where to?" bar, looking like a Material search bar: opens the search. */
@Composable
fun WhereToBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth().height(56.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Text(
                stringResource(R.string.where_to),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
        }
    }
}

package com.mohitkyadav.whybvg.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.Coordinate
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.StopCatalog
import com.mohitkyadav.whybvg.core.TripRoute
import com.mohitkyadav.whybvg.core.displayName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-screen Material search over the bundled stop list (no API calls).
 * Accents and S/U prefixes are ignored; with an empty query it lists
 * [suggestions] and then the stops nearest to [here].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StopSearch(
    here: Coordinate?,
    added: Set<String>,
    onPick: (Stop) -> Unit,
    onClose: () -> Unit,
    placeholder: String = stringResource(R.string.search_stops),
    suggestions: List<Stop> = emptyList(),
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    BackHandler(onBack = onClose)

    val catalog by produceState<StopCatalog?>(null) { value = StopCatalog.get(context) }
    val results by produceState(emptyList<StopCatalog.Entry>(), catalog, query, here) {
        val c = catalog ?: return@produceState
        value = withContext(Dispatchers.Default) { c.search(query, here) }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = { query = it },
                onSearch = {},
                expanded = true,
                onExpandedChange = { if (!it) onClose() },
                placeholder = { Text(placeholder) },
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
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (query.isBlank() && suggestions.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.your_favourites)) }
                items(suggestions, key = { "fav-" + it.id }) { stop ->
                    val entry = catalog?.entry(stop.id)
                    ResultRow(
                        name = stop.name,
                        product = stop.mainProduct ?: entry?.stop?.mainProduct,
                        badges = entry?.badges.orEmpty(),
                        distance = null,
                        isAdded = false,
                        onClick = { onPick(entry?.stop ?: stop) },
                    )
                }
            }
            if (query.isBlank() && here != null && results.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.nearest_stops)) }
            }
            items(results, key = { it.id }) { entry ->
                ResultRow(
                    name = entry.name,
                    product = entry.stop.mainProduct,
                    badges = entry.badges,
                    distance = here?.let { TripRoute.metres(it, entry.coordinate) },
                    isAdded = entry.id in added,
                    onClick = { onPick(entry.stop) },
                )
            }
            if (query.isNotBlank() && results.isEmpty() && catalog != null) {
                item {
                    Text(
                        stringResource(R.string.no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultRow(
    name: String,
    product: String?,
    badges: List<com.mohitkyadav.whybvg.core.Line>,
    distance: Double?,
    isAdded: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(displayName(name), maxLines = 1) },
        supportingContent = if (badges.isEmpty()) null else {
            {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    maxLines = 2,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    badges.take(12).forEach { LineBadge(it, compact = true) }
                }
            }
        },
        leadingContent = { ProductIcon(product, size = 36.dp) },
        trailingContent = when {
            isAdded -> {
                { Icon(Icons.Filled.CheckCircle, stringResource(R.string.added), tint = MaterialTheme.colorScheme.primary) }
            }
            distance != null -> {
                { Text(formatDistance(distance), style = MaterialTheme.typography.labelMedium) }
            }
            else -> null
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().clickable(enabled = !isAdded, onClick = onClick),
    )
}

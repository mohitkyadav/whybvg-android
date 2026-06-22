@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.mohitkyadav.whyberlin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohitkyadav.whyberlin.core.AppLanguage
import com.mohitkyadav.whyberlin.core.ApiClient
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.Settings
import com.mohitkyadav.whyberlin.core.SettingsStore
import com.mohitkyadav.whyberlin.core.Stop
import com.mohitkyadav.whyberlin.core.Theme
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableColumn
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(settings: SettingsStore) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Section(tr(L.Key.THEME)) {
            Segmented(
                options = listOf(
                    Theme.SYSTEM to tr(L.Key.THEME_SYSTEM),
                    Theme.LIGHT to tr(L.Key.THEME_LIGHT),
                    Theme.DARK to tr(L.Key.THEME_DARK),
                ),
                selected = settings.theme,
                onSelect = settings::updateTheme,
            )
        }

        Section(tr(L.Key.LANGUAGE)) {
            Segmented(
                options = listOf(
                    AppLanguage.EN to "English",
                    AppLanguage.DE to "Deutsch",
                    AppLanguage.PT to "Português",
                ),
                selected = settings.language,
                onSelect = settings::updateLanguage,
            )
        }

        Section(tr(L.Key.REFRESH_INTERVAL)) {
            Segmented(
                options = Settings.REFRESH_PRESETS.map { it to refreshLabel(it) },
                selected = settings.refreshMs,
                onSelect = settings::updateRefreshMs,
            )
        }

        Section("${tr(L.Key.MAX_DEPARTURES)}: ${settings.maxRows}") {
            Slider(
                value = settings.maxRows.toFloat(),
                onValueChange = { settings.updateMaxRows(it.roundToInt()) },
                valueRange = Settings.MAX_ROWS_RANGE.first.toFloat()..Settings.MAX_ROWS_RANGE.last.toFloat(),
                steps = (Settings.MAX_ROWS_RANGE.last - Settings.MAX_ROWS_RANGE.first - 1),
            )
        }

        Section(tr(L.Key.ADD_STOP)) { AddStopSection(settings) }

        FavouritesSection(settings)
    }
}

@Composable
private fun AddStopSection(settings: SettingsStore) {
    val palette = LocalPalette.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Stop>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); searching = false; return@LaunchedEffect }
        searching = true
        delay(300)
        results = try { ApiClient().searchStops(q) } catch (e: Exception) { emptyList() }
        searching = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr(L.Key.SEARCH_PLACEHOLDER)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (searching) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.bvg)
                Text(tr(L.Key.SEARCHING), color = palette.inkMuted, fontFamily = FiraSans, fontSize = 14.sp)
            }
        }
        results.forEach { stop ->
            val added = settings.isFavourite(stop.id)
            ListItem(
                headlineContent = { Text(stop.name, fontFamily = FiraSans, maxLines = 1) },
                trailingContent = {
                    Icon(
                        if (added) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = null,
                        tint = if (added) palette.inkFaint else palette.bvg,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickableIf(!added) { settings.addFavourite(stop) },
            )
        }
    }
}

@Composable
private fun FavouritesSection(settings: SettingsStore) {
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${tr(L.Key.YOUR_STOPS)} (${settings.favourites.size})".uppercase(),
                color = palette.inkMuted, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            if (settings.favourites.map { it.id } != Settings.defaultStops.map { it.id }) {
                TextButton(onClick = { settings.resetFavourites() }) {
                    Text(tr(L.Key.RESET), fontFamily = FiraSans, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (settings.favourites.isEmpty()) {
            Text(tr(L.Key.NO_FAVOURITES), color = palette.inkMuted, fontFamily = FiraSans, fontSize = 14.sp)
            return@Column
        }

        ReorderableColumn(
            list = settings.favourites,
            onSettle = { from, to -> settings.moveFavourite(from, to) },
        ) { _, stop, _ ->
            key(stop.id) {
                ListItem(
                    headlineContent = { Text(stop.name, fontFamily = FiraSans, fontSize = 15.sp, maxLines = 1) },
                    leadingContent = {
                        Icon(
                            Icons.Filled.DragHandle,
                            contentDescription = null,
                            tint = palette.inkFaint,
                            modifier = Modifier.draggableHandle(),
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { settings.removeFavourite(stop.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = tr(L.Key.REMOVE), tint = palette.inkMuted)
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(color = palette.line)
            }
        }
    }
}

@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
            ) {
                Text(label, fontFamily = FiraSans, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title.uppercase(),
            color = palette.inkMuted, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        )
        content()
    }
}

private fun refreshLabel(ms: Int): String {
    val s = ms / 1000
    return if (s < 60) "${s}s" else "${s / 60}m"
}

private fun Modifier.clickableIf(enabled: Boolean, onClick: () -> Unit): Modifier =
    if (enabled) this.clickable(onClick = onClick) else this

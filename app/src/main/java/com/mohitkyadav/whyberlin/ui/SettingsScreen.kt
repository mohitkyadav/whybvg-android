package com.mohitkyadav.whyberlin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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

@Composable
fun SettingsScreen(settings: SettingsStore) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Appearance
        Section(tr(L.Key.THEME)) {
            SegRow(
                options = listOf(
                    Theme.SYSTEM to tr(L.Key.THEME_SYSTEM),
                    Theme.LIGHT to tr(L.Key.THEME_LIGHT),
                    Theme.DARK to tr(L.Key.THEME_DARK),
                ),
                selected = settings.theme,
                onSelect = { settings.updateTheme(it) },
            )
        }
        Section(tr(L.Key.LANGUAGE)) {
            SegRow(
                options = listOf(
                    AppLanguage.EN to "English",
                    AppLanguage.DE to "Deutsch",
                    AppLanguage.PT to "Português",
                ),
                selected = settings.language,
                onSelect = { settings.updateLanguage(it) },
            )
        }

        // Behaviour
        Section(tr(L.Key.REFRESH_INTERVAL)) {
            SegRow(
                options = Settings.REFRESH_PRESETS.map { it to refreshLabel(it) },
                selected = settings.refreshMs,
                onSelect = { settings.updateRefreshMs(it) },
            )
        }
        Section(tr(L.Key.MAX_DEPARTURES)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepButton(Icons.Filled.Remove) { settings.updateMaxRows(settings.maxRows - 1) }
                Text("${settings.maxRows}", color = palette.ink, fontFamily = FiraMono, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                StepButton(Icons.Filled.Add) { settings.updateMaxRows(settings.maxRows + 1) }
            }
        }

        // Add stop
        Section(tr(L.Key.ADD_STOP)) { AddStopSection(settings) }

        // Favourites
        Section("${tr(L.Key.YOUR_STOPS)} (${settings.favourites.size})", trailing = {
            if (settings.favourites.map { it.id } != Settings.defaultStops.map { it.id }) {
                Text(
                    tr(L.Key.RESET), color = palette.bvg, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.clickable { settings.resetFavourites() },
                )
            }
        }) {
            if (settings.favourites.isEmpty()) {
                Text(tr(L.Key.NO_FAVOURITES), color = palette.inkMuted, fontFamily = FiraSans, fontSize = 13.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                settings.favourites.forEach { stop ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(stop.name, color = palette.ink, fontFamily = FiraSans, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Filled.Close, tr(L.Key.REMOVE), tint = palette.lateHard,
                            modifier = Modifier.size(20.dp).clickable { settings.removeFavourite(stop.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddStopSection(settings: SettingsStore) {
    val palette = LocalPalette.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Stop>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffectQuery(query) {
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); searching = false; return@LaunchedEffectQuery }
        searching = true
        delay(300)
        results = try { ApiClient().searchStops(q) } catch (e: Exception) { emptyList() }
        searching = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr(L.Key.SEARCH_PLACEHOLDER), color = palette.inkFaint, fontFamily = FiraSans, fontSize = 14.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = palette.board,
                unfocusedContainerColor = palette.board,
                focusedTextColor = palette.ink,
                unfocusedTextColor = palette.ink,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (searching) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.6.dp, color = palette.bvg)
                Text(tr(L.Key.SEARCHING), color = palette.inkMuted, fontFamily = FiraSans, fontSize = 13.sp)
            }
        }
        results.forEach { stop ->
            val added = settings.isFavourite(stop.id)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(enabled = !added) { settings.addFavourite(stop) }.padding(vertical = 4.dp),
            ) {
                Text(stop.name, color = palette.ink, fontFamily = FiraSans, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                Icon(
                    if (added) Icons.Filled.Check else Icons.Filled.Add,
                    null, tint = if (added) palette.inkFaint else palette.bvg, modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun <T> SegRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val palette = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) palette.bvg else palette.board)
                    .border(1.dp, palette.line, RoundedCornerShape(8.dp))
                    .clickable { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    label,
                    color = if (active) palette.bvgInk else palette.inkSoft,
                    fontFamily = FiraSans, fontWeight = FontWeight.Medium, fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.board)
            .border(1.dp, palette.line, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = palette.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Section(title: String, trailing: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title.uppercase(), color = palette.inkMuted, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
            trailing()
        }
        content()
    }
}

private fun refreshLabel(ms: Int): String {
    val s = ms / 1000
    return if (s < 60) "${s}s" else "${s / 60}m"
}

/** Tiny wrapper so the query effect re-keys on the query string. */
@Composable
private fun LaunchedEffectQuery(key: String, block: suspend () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(key) { block() }
}

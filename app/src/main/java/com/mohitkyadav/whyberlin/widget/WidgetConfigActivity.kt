package com.mohitkyadav.whyberlin.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.mohitkyadav.whyberlin.core.ApiClient
import com.mohitkyadav.whyberlin.core.L
import com.mohitkyadav.whyberlin.core.Settings
import com.mohitkyadav.whyberlin.core.SettingsStore
import com.mohitkyadav.whyberlin.core.Stop
import com.mohitkyadav.whyberlin.core.palette
import com.mohitkyadav.whyberlin.ui.FiraSans
import com.mohitkyadav.whyberlin.ui.LocalLang
import com.mohitkyadav.whyberlin.ui.LocalPalette
import com.mohitkyadav.whyberlin.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Launched when the widget is added (and re-openable on Android 12+). Lets the
 *  user pick which stop a given widget shows, saved per appWidgetId. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val settings = SettingsStore(this)
        setContent {
            val palette = settings.theme.palette(isSystemInDarkTheme())
            CompositionLocalProvider(
                LocalPalette provides palette,
                LocalLang provides settings.language,
            ) {
                ConfigScreen(settings) { stop -> confirm(appWidgetId, stop) }
            }
        }
    }

    private fun confirm(appWidgetId: Int, stop: Stop) {
        val ctx = applicationContext
        // SharedPreferences copy (fallback / reuse elsewhere).
        Settings.setWidgetStop(Settings.prefs(ctx), appWidgetId, stop)
        lifecycleScope.launch {
            try {
                val glanceId = GlanceAppWidgetManager(ctx).getGlanceIdBy(appWidgetId)
                // Authoritative per-widget state, committed before the render.
                updateAppWidgetState(ctx, glanceId) { prefs ->
                    prefs[WIDGET_STOP_ID] = stop.id
                    prefs[WIDGET_STOP_NAME] = stop.name
                }
                WhyberlinWidget().update(ctx, glanceId)
            } catch (e: Exception) {
                runCatching { WhyberlinWidget().updateAll(ctx) }
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

@Composable
private fun ConfigScreen(settings: SettingsStore, onPick: (Stop) -> Unit) {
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

    val list = if (results.isNotEmpty() || query.trim().length >= 2) results else settings.favourites

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.board)
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = tr(L.Key.ADD_STOP),
            color = palette.ink, fontFamily = FiraSans, fontWeight = FontWeight.Black, fontSize = 20.sp,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr(L.Key.SEARCH_PLACEHOLDER), color = palette.inkFaint, fontFamily = FiraSans) },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = palette.panel,
                unfocusedContainerColor = palette.panel,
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
        if (results.isEmpty() && query.trim().length < 2 && settings.favourites.isNotEmpty()) {
            Text(tr(L.Key.YOUR_STOPS).uppercase(), color = palette.inkMuted, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(list, key = { it.id }) { stop ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(stop) }
                        .padding(vertical = 12.dp),
                ) {
                    Text(stop.name, color = palette.ink, fontFamily = FiraSans, fontSize = 15.sp, maxLines = 1)
                }
            }
        }
    }
}

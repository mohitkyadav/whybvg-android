package com.mohitkyadav.whybvg.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.res.stringResource
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.LocationProvider
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.Store
import com.mohitkyadav.whybvg.core.toCoordinate
import com.mohitkyadav.whybvg.ui.StopSearch
import com.mohitkyadav.whybvg.ui.WhyBvgTheme
import kotlinx.coroutines.launch

/** Shown when the widget is added (and to change it later): pick its stop. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val store = Store(this)
        val here = LocationProvider.lastKnown(this)?.toCoordinate()

        setContent {
            WhyBvgTheme {
                StopSearch(
                    here = here,
                    added = emptySet(),
                    suggestions = store.favourites,
                    placeholder = stringResource(R.string.widget_pick_stop),
                    onPick = { confirm(store, appWidgetId, it) },
                    onClose = { finish() },
                )
            }
        }
    }

    private fun confirm(store: Store, appWidgetId: Int, stop: Stop) {
        store.setWidgetStop(appWidgetId, stop.copy(distance = null))
        lifecycleScope.launch {
            runCatching {
                val glanceId = GlanceAppWidgetManager(applicationContext).getGlanceIdBy(appWidgetId)
                WhyBVGWidget().update(applicationContext, glanceId)
            }
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}

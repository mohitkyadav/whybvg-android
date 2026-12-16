package com.mohitkyadav.whybvg.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.ColorFilter
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mohitkyadav.whybvg.MainActivity
import com.mohitkyadav.whybvg.R
import com.mohitkyadav.whybvg.core.BvgClient
import com.mohitkyadav.whybvg.core.Departure
import com.mohitkyadav.whybvg.core.DepartureBoards
import com.mohitkyadav.whybvg.core.Stop
import com.mohitkyadav.whybvg.core.Store
import com.mohitkyadav.whybvg.core.displayName
import com.mohitkyadav.whybvg.ui.badgeColors
import com.mohitkyadav.whybvg.ui.formatClock
import java.time.Instant

private val VERY_LATE = androidx.compose.ui.graphics.Color(0xFFDC2626)

/**
 * Home-screen board for one stop, built from native Glance views in the
 * system's (dynamic) colours. Shows clock times, which stay right between
 * updates (every 30 min, or the refresh button). Tap → the stop in the app.
 */
class WhyBVGWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val store = Store(context)
        val stop = store.widgetStop(appWidgetId) ?: store.favourites.firstOrNull()
        var departures: List<Departure> = emptyList()
        var failed = false
        if (stop != null) {
            try {
                departures = BvgClient.departures(stop.id)
            } catch (e: Exception) {
                failed = true
            }
        }
        val fetchedAt = Instant.now()
        provideContent {
            GlanceTheme { WidgetBoard(stop, departures, failed, fetchedAt) }
        }
    }
}

class WhyBVGWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WhyBVGWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = Store(context)
        appWidgetIds.forEach { store.removeWidget(it) }
    }
}

class RefreshWidget : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WhyBVGWidget().update(context, glanceId)
    }
}

@Composable
private fun WidgetBoard(stop: Stop?, departures: List<Departure>, failed: Boolean, fetchedAt: Instant) {
    val context = LocalContext.current
    val size = LocalSize.current
    val open = Intent(context, MainActivity::class.java).apply {
        if (stop != null) {
            action = Intent.ACTION_VIEW
            data = Uri.parse("whybvg://stop/${stop.id}")
        }
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    val onSurface = GlanceTheme.colors.onSurface
    val muted = GlanceTheme.colors.onSurfaceVariant

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clickable(actionStartActivity(open)),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stop?.let { displayName(it.name) } ?: context.getString(R.string.widget_no_stop),
                style = TextStyle(color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(formatClock(context, fetchedAt), style = TextStyle(color = muted, fontSize = 11.sp))
            Spacer(GlanceModifier.width(4.dp))
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = context.getString(R.string.refresh),
                colorFilter = ColorFilter.tint(muted),
                modifier = GlanceModifier.size(28.dp).padding(5.dp).clickable(actionRunCallback<RefreshWidget>()),
            )
        }
        Spacer(GlanceModifier.height(6.dp))

        val rows = DepartureBoards.upcoming(departures, Instant.now(), null, scheduled = false)
        when {
            stop == null -> Unit
            failed -> Message(context.getString(R.string.widget_failed))
            rows.isEmpty() -> Message(context.getString(R.string.no_departures, DepartureBoards.WINDOW_MINUTES))
            else -> {
                val fit = ((size.height.value - 44) / 26).toInt().coerceIn(1, 10)
                rows.take(fit).forEach { g -> DepartureLine(g.lead) }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp))
}

@Composable
private fun DepartureLine(d: Departure) {
    val context = LocalContext.current
    val (fg, bg) = d.line.badgeColors
    val corner = when (d.line.product) {
        "suburban" -> 10.dp // a pill
        "subway" -> 0.dp
        else -> 4.dp
    }
    Row(
        GlanceModifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            GlanceModifier.width(42.dp).height(20.dp).background(ColorProvider(bg)).cornerRadius(corner),
            contentAlignment = Alignment.Center,
        ) {
            Text(d.line.name ?: "?", style = TextStyle(color = ColorProvider(fg), fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        Spacer(GlanceModifier.width(10.dp))
        Text(
            d.direction?.let(::displayName) ?: "—",
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        val time = d.time
        val text = when {
            d.cancelled || time == null -> "✕"
            d.delayMinutes > 0 -> formatClock(context, time) + " +" + d.delayMinutes
            else -> formatClock(context, time)
        }
        Text(
            text,
            style = TextStyle(
                color = if (d.delayMinutes >= 5 || d.cancelled) ColorProvider(VERY_LATE) else GlanceTheme.colors.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}

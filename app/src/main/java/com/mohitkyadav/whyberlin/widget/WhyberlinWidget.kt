package com.mohitkyadav.whyberlin.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.background
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.runtime.Composable
import com.mohitkyadav.whyberlin.MainActivity
import com.mohitkyadav.whyberlin.core.ApiClient
import com.mohitkyadav.whyberlin.core.BoardRow
import com.mohitkyadav.whyberlin.core.Countdown
import com.mohitkyadav.whyberlin.core.Departure
import com.mohitkyadav.whyberlin.core.DeparturePipeline
import com.mohitkyadav.whyberlin.core.Departures
import com.mohitkyadav.whyberlin.core.Settings
import com.mohitkyadav.whyberlin.core.Stop
import com.mohitkyadav.whyberlin.core.pillColor
import java.time.Instant

private val Board = Color(0xFF0B0B0E)
private val Bvg = Color(0xFFF0D722)
private val Ink = Color(0xFFF4F4F5)
private val InkMuted = Color(0xFFA1A1AA)
private val Led = Color(0xFFFFB000)
private val ErrorRed = Color(0xFFFCA5A5)

class WhyberlinWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = Settings.prefs(context)
        val stop = Settings.stops(prefs).firstOrNull()
        var departures: List<Departure> = emptyList()
        var failed = false
        if (stop != null) {
            try {
                departures = ApiClient().fetchDepartures(stop.id)
            } catch (e: Exception) {
                failed = true
            }
        }
        provideContent {
            GlanceTheme { WidgetContent(stop, departures, failed) }
        }
    }
}

class WhyberlinWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WhyberlinWidget()
}

@Composable
private fun WidgetContent(stop: Stop?, departures: List<Departure>, failed: Boolean) {
    val now = Instant.now()
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Board))
            .padding(12.dp)
            .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = stop?.name ?: "whyberlin",
                style = TextStyle(color = ColorProvider(Ink), fontWeight = FontWeight.Bold, fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Text("whyberlin", style = TextStyle(color = ColorProvider(Bvg), fontWeight = FontWeight.Bold, fontSize = 11.sp))
        }
        Spacer(GlanceModifier.height(5.dp))
        Box(GlanceModifier.fillMaxWidth().height(2.dp).background(ColorProvider(Bvg))) {}
        Spacer(GlanceModifier.height(6.dp))

        when {
            stop == null -> Text("No stops yet.", style = TextStyle(color = ColorProvider(InkMuted), fontSize = 12.sp))
            failed -> Text("Could not load data.", style = TextStyle(color = ColorProvider(ErrorRed), fontSize = 12.sp))
            else -> {
                val rows = DeparturePipeline.boardRows(departures, now, emptyList(), maxRows = 6)
                if (rows.isEmpty()) {
                    Text("No departures in the next 30 minutes.", style = TextStyle(color = ColorProvider(InkMuted), fontSize = 12.sp))
                } else {
                    rows.forEach { WidgetRow(it, now) }
                }
            }
        }
    }
}

@Composable
private fun WidgetRow(row: BoardRow, now: Instant) {
    val dep = row.departure
    val pc = dep.line.pillColor()
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier
                .background(ColorProvider(pc.bg))
                .cornerRadius(4.dp)
                .padding(horizontal = 5.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(dep.line.name ?: "—", style = TextStyle(color = ColorProvider(pc.fg), fontWeight = FontWeight.Bold, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = dep.direction ?: "—",
            style = TextStyle(color = ColorProvider(Ink), fontSize = 13.sp),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(countdownText(row, now), style = TextStyle(color = ColorProvider(Led), fontWeight = FontWeight.Bold, fontSize = 13.sp))
    }
}

private fun countdownText(row: BoardRow, now: Instant): String = when (val cd = Departures.countdown(row.departure, now)) {
    is Countdown.Cancelled -> "✕"
    is Countdown.Now -> "now"
    is Countdown.Minutes -> "${cd.value} min"
}

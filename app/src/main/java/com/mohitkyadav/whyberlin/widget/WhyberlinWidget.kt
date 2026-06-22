package com.mohitkyadav.whyberlin.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mohitkyadav.whyberlin.MainActivity
import com.mohitkyadav.whyberlin.R
import com.mohitkyadav.whyberlin.core.ApiClient
import com.mohitkyadav.whyberlin.core.Countdown
import com.mohitkyadav.whyberlin.core.Departure
import com.mohitkyadav.whyberlin.core.DeparturePipeline
import com.mohitkyadav.whyberlin.core.Departures
import com.mohitkyadav.whyberlin.core.Settings
import com.mohitkyadav.whyberlin.core.Stop
import com.mohitkyadav.whyberlin.core.pillColor
import java.time.Instant

internal val WIDGET_STOP_ID = stringPreferencesKey("stopId")
internal val WIDGET_STOP_NAME = stringPreferencesKey("stopName")

private const val MAX_ROWS = 4
private const val BOARD = 0xFF0B0B0E.toInt()
private const val BVG = 0xFFF0D722.toInt()
private const val INK = 0xFFF4F4F5.toInt()
private const val INK_MUTED = 0xFFA1A1AA.toInt()
private const val LED = 0xFFFFB000.toInt()
private const val ERROR = 0xFFFCA5A5.toInt()

class WhyberlinWidget : GlanceAppWidget() {
    // Render the bitmap at the widget's actual size (not the min), so the
    // dotted font is crisp and correctly sized instead of upscaled.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val sp = Settings.prefs(context)
        // Per-widget choice from Glance state (race-free); fall back to the
        // SharedPreferences copy, then to the first favourite.
        val state = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val stop = state[WIDGET_STOP_ID]?.let { Stop(it, state[WIDGET_STOP_NAME] ?: it) }
            ?: Settings.widgetStop(sp, GlanceAppWidgetManager(context).getAppWidgetId(id))
            ?: Settings.stops(sp).firstOrNull()
        var departures: List<Departure> = emptyList()
        var failed = false
        if (stop != null) {
            try {
                departures = ApiClient().fetchDepartures(stop.id)
            } catch (e: Exception) {
                failed = true
            }
        }
        provideContent { WidgetImage(stop, departures, failed) }
    }
}

class WhyberlinWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WhyberlinWidget()
}

@Composable
private fun WidgetImage(stop: Stop?, departures: List<Departure>, failed: Boolean) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val w = (size.width.value * density).toInt().coerceAtLeast(1)
    val h = (size.height.value * density).toInt().coerceAtLeast(1)
    val bitmap = renderBoard(context, w, h, density, stop, departures, failed)

    Image(
        provider = ImageProvider(bitmap),
        contentDescription = stop?.name,
        contentScale = ContentScale.FillBounds,
        modifier = GlanceModifier.fillMaxSize()
            .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
    )
}

/** Draw the board to a bitmap using the real Doto/Fira typefaces (Glance text
 *  can't load custom TTFs, so we render the dotted font ourselves). */
private fun renderBoard(
    context: Context,
    w: Int,
    h: Int,
    density: Float,
    stop: Stop?,
    departures: List<Departure>,
    failed: Boolean,
): Bitmap {
    fun dp(v: Float) = v * density
    val doto = runCatching { context.resources.getFont(R.font.doto) }.getOrDefault(Typeface.DEFAULT_BOLD)
    val firaBold = runCatching { context.resources.getFont(R.font.firasans_bold) }.getOrDefault(Typeface.DEFAULT_BOLD)

    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(BOARD)

    val pad = dp(14f)
    val now = Instant.now()

    // Header — stop name only (no wordmark)
    val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = firaBold; color = INK; textSize = dp(13f)
    }
    val title = (stop?.name ?: "whyberlin").uppercase()
    val titleMax = (w - pad * 2).coerceAtLeast(dp(40f))
    val titleEllip = TextUtils.ellipsize(title, headerPaint, titleMax, TextUtils.TruncateAt.END)
    var y = pad + dp(11f)
    canvas.drawText(titleEllip, 0, titleEllip.length, pad, y, headerPaint)

    // Yellow divider
    y += dp(11f)
    val barPaint = Paint().apply { color = BVG }
    canvas.drawRect(pad, y, w - pad, y + dp(2f), barPaint)
    y += dp(14f)

    val msgPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = doto; textSize = dp(13f) }
    if (stop == null) {
        msgPaint.color = INK_MUTED
        canvas.drawText("No stops yet.", pad, y + dp(12f), msgPaint)
        return bmp
    }
    if (failed) {
        msgPaint.color = ERROR
        canvas.drawText("Could not load data.", pad, y + dp(12f), msgPaint)
        return bmp
    }

    val rows = DeparturePipeline.boardRows(departures, now, emptyList(), maxRows = MAX_ROWS)
    if (rows.isEmpty()) {
        msgPaint.color = INK_MUTED
        canvas.drawText("No departures in 30 min.", pad, y + dp(12f), msgPaint)
        return bmp
    }

    // Rows fill the remaining height evenly, with breathing room.
    val available = h - y - pad
    val rowH = (available / rows.size).coerceIn(dp(32f), dp(48f))
    val badgeColW = dp(48f)
    val badgeH = dp(22f)
    val gap = dp(12f)

    val badgeText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = firaBold; textAlign = Paint.Align.CENTER }
    val destPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = doto; color = INK; textSize = dp(15f) }
    val cdPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = doto; color = LED; textSize = dp(15f); textAlign = Paint.Align.RIGHT }
    val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG)
    val destMid = (destPaint.descent() + destPaint.ascent()) / 2

    rows.forEachIndexed { i, row ->
        val dep = row.departure
        val cy = y + rowH * i + rowH / 2
        val pc = dep.line.pillColor()
        badgeBg.color = pc.bg.toArgb()
        badgeText.color = pc.fg.toArgb()

        if (dep.line.product == "bus") {
            // True circle, centered in the fixed badge column
            val cxB = pad + badgeColW / 2
            canvas.drawCircle(cxB, cy, dp(13f), badgeBg)
            badgeText.textSize = dp(10.5f)
            canvas.drawText(dep.line.name ?: "—", cxB, cy - (badgeText.descent() + badgeText.ascent()) / 2, badgeText)
        } else {
            val rect = RectF(pad, cy - badgeH / 2, pad + badgeColW, cy + badgeH / 2)
            canvas.drawRoundRect(rect, dp(5f), dp(5f), badgeBg)
            badgeText.textSize = dp(12f)
            canvas.drawText(dep.line.name ?: "—", rect.centerX(), cy - (badgeText.descent() + badgeText.ascent()) / 2, badgeText)
        }

        // Countdown (right-aligned)
        val cdStr = countdownText(row, now)
        canvas.drawText(cdStr, w - pad, cy - destMid, cdPaint)
        val cdW = cdPaint.measureText(cdStr)

        // Destination (aligned column start → lines up across rows)
        val destX = pad + badgeColW + gap
        val destMax = (w - pad - cdW - dp(12f) - destX).coerceAtLeast(dp(20f))
        val destStr = TextUtils.ellipsize(dep.direction ?: "—", destPaint, destMax, TextUtils.TruncateAt.END)
        canvas.drawText(destStr, 0, destStr.length, destX, cy - destMid, destPaint)
    }
    return bmp
}

private fun countdownText(row: com.mohitkyadav.whyberlin.core.BoardRow, now: Instant): String =
    when (val cd = Departures.countdown(row.departure, now)) {
        is Countdown.Cancelled -> "✕"
        is Countdown.Now -> "now"
        is Countdown.Minutes -> "${cd.value} min"
    }

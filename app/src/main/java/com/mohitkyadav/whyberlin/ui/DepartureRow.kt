package com.mohitkyadav.whyberlin.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohitkyadav.whyberlin.core.AppLanguage
import com.mohitkyadav.whyberlin.core.BoardRow
import com.mohitkyadav.whyberlin.core.Countdown
import com.mohitkyadav.whyberlin.core.DelayClass
import com.mohitkyadav.whyberlin.core.Departures
import com.mohitkyadav.whyberlin.core.Format
import com.mohitkyadav.whyberlin.core.L

@Composable
fun DepartureRow(row: BoardRow, language: AppLanguage) {
    val palette = LocalPalette.current
    val now = LocalClock.current
    val dep = row.departure

    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(dep.line)
        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dep.direction ?: "—",
                color = palette.ink.copy(alpha = if (dep.cancelled) 0.5f else 1f),
                fontFamily = Doto,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                textDecoration = if (dep.cancelled) TextDecoration.LineThrough else null,
                modifier = Modifier.basicMarquee(),
            )
            MetaLine(row, language)
        }

        Spacer(Modifier.width(8.dp))
        CountdownColumn(row)
    }
}

@Composable
private fun MetaLine(row: BoardRow, language: AppLanguage) {
    val palette = LocalPalette.current
    val dep = row.departure
    val parts = buildList {
        dep.effectiveTime?.let { add(Format.clock(it) to palette.inkMuted) }
        delayText(dep.delay, dep.cancelled, palette)?.let { add(it) }
        Format.platformLabel(dep.platform, language)?.let { add(it to palette.inkMuted) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, (text, color) ->
            if (i > 0) Text("·", color = palette.inkFaint, fontFamily = FiraMono, fontSize = 11.sp)
            Text(text, color = color, fontFamily = FiraMono, fontSize = 11.sp, maxLines = 1)
        }
    }
}

private fun delayText(delaySeconds: Int?, cancelled: Boolean, palette: com.mohitkyadav.whyberlin.core.Palette): Pair<String, Color>? {
    val cls = Departures.delayClass(delaySeconds, cancelled)
    if (cls == DelayClass.NONE) return null
    val m = Departures.delayMinutes(delaySeconds)
    val str = if (m > 0) "+$m" else "$m"
    val color = when (cls) {
        DelayClass.EARLY -> palette.early
        DelayClass.LATE_SOFT -> palette.lateSoft
        DelayClass.LATE_HARD -> palette.lateHard
        DelayClass.NONE -> palette.inkMuted
    }
    return "$str min" to color
}

@Composable
private fun CountdownColumn(row: BoardRow) {
    val palette = LocalPalette.current
    val now = LocalClock.current
    val dep = row.departure

    Column(
        modifier = Modifier.widthIn(min = 56.dp),
        horizontalAlignment = Alignment.End,
    ) {
        when (val cd = Departures.countdown(dep, now)) {
            is Countdown.Cancelled -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Block, null, tint = palette.lateHard, modifier = Modifier.width(14.dp))
                Spacer(Modifier.width(3.dp))
                Text(tr(L.Key.CANCELLED), color = palette.lateHard, fontFamily = FiraSans, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            is Countdown.Now -> BlinkingNow()
            is Countdown.Minutes -> Row(verticalAlignment = Alignment.Bottom) {
                Text("${cd.value}", color = palette.led, fontFamily = Doto, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                Spacer(Modifier.width(2.dp))
                Text(tr(L.Key.MIN), color = palette.led, fontFamily = FiraMono, fontSize = 10.sp)
            }
        }
        Departures.nextHintMinutes(row.next, now)?.let { next ->
            Text(
                "${tr(L.Key.NEXT)} $next ${tr(L.Key.MIN)}",
                color = palette.inkFaint, fontFamily = FiraMono, fontSize = 10.sp,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun BlinkingNow() {
    val palette = LocalPalette.current
    val transition = rememberInfiniteTransition(label = "now")
    val a by transition.animateFloat(
        initialValue = 1f, targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "nowAlpha",
    )
    Text(
        tr(L.Key.NOW),
        color = palette.led,
        fontFamily = Doto,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        modifier = Modifier.alpha(a),
    )
}

package com.gannastro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max

/** Daily candles with BULLISH cycles (swing low -> high) shaded green and BEARISH cycles (high -> low) shaded red. */
@Composable
fun CycleChart(daily: List<Candle>, zz: List<Pivot>, hits: List<DateHit>, cyc: CycleStats?, today: LocalDate) {
    if (daily.size < 30) { Text("Press Go to load daily history", color = Color.Gray); return }
    val vis = daily.takeLast(200); val fut = 45; val slots = (vis.size + fut).toFloat()
    val dates = vis.map { it.dt.toLocalDate() }; val last = dates.last()
    val tm = rememberTextMeasurer()
    fun slot(d: LocalDate): Float =
        if (!d.isAfter(last)) { val i = dates.indexOfFirst { !it.isBefore(d) }; (if (i < 0) dates.size - 1 else i).toFloat() }
        else dates.size - 1 + ChronoUnit.DAYS.between(last, d) * 5f / 7f
    Canvas(Modifier.fillMaxWidth().height(400.dp)) {
        val lo0 = vis.minOf { it.l }; val hi0 = vis.maxOf { it.h }; val pad = (hi0 - lo0) * 0.06
        val lo = lo0 - pad; val hi = hi0 + pad
        fun y(p: Double) = (size.height * (1 - (p - lo) / (hi - lo))).toFloat()
        fun x(s: Float) = size.width * (s + 0.5f) / slots
        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
        val first = dates.first()
        // 1) cycle bands
        for (i in 0 until zz.size - 1) {
            val a = zz[i]; val b = zz[i + 1]
            if (b.date.isBefore(first)) continue
            val sa = slot(a.date); val sb = slot(b.date); val col = if (!a.high) BullGreen else BearRed
            drawRect(col.copy(alpha = 0.14f), Offset(x(sa), 0f), Size(max(2f, x(sb) - x(sa)), size.height))
            if (x(sb) - x(sa) > 34f)
                drawText(tm, "${ChronoUnit.DAYS.between(a.date, b.date)}d", Offset((x(sa) + x(sb)) / 2 - 12f, 4f), TextStyle(color = col, fontSize = 10.sp))
        }
        zz.lastOrNull()?.let { p ->
            val col = if (!p.high) BullGreen else BearRed
            drawRect(col.copy(alpha = 0.07f), Offset(x(slot(p.date)), 0f), Size(max(2f, x((dates.size - 1).toFloat()) - x(slot(p.date))), size.height))
        }
        // 2) candles
        val bw = size.width / slots * 0.6f
        vis.forEachIndexed { i, k ->
            val col = if (k.c >= k.o) BullGreen else BearRed; val cx = x(i.toFloat())
            drawLine(col.copy(alpha = 0.9f), Offset(cx, y(k.h)), Offset(cx, y(k.l)), 1f)
            drawRect(col, Offset(cx - bw / 2, y(max(k.o, k.c))), Size(bw, max(1f, abs(y(k.o) - y(k.c)))))
        }
        // 3) zigzag cycle line (green up-legs, red down-legs)
        for (i in 0 until zz.size - 1) {
            val a = zz[i]; val b = zz[i + 1]
            if (b.date.isBefore(first)) continue
            drawLine(if (!a.high) BullGreen else BearRed, Offset(x(slot(a.date)), y(a.price)), Offset(x(slot(b.date)), y(b.price)), 3.5f)
        }
        zz.lastOrNull()?.let { p ->
            drawLine(if (!p.high) BullGreen else BearRed, Offset(x(slot(p.date)), y(p.price)), Offset(x((dates.size - 1).toFloat()), y(vis.last().c)), 3f, pathEffect = dash)
        }
        // 4) today + projected Gann/astro dates + average-cycle turn
        val tx = x((dates.size - 1).toFloat())
        drawLine(Color.Gray, Offset(tx, 0f), Offset(tx, size.height), 1.5f)
        hits.filter { it.date.isAfter(last) && slot(it.date) < slots }.forEach { h ->
            val xs = x(slot(h.date)); val p = h.score >= 3
            drawLine(Gold.copy(alpha = if (p) 1f else 0.5f), Offset(xs, 0f), Offset(xs, size.height), if (p) 3f else 1.5f)
        }
        cyc?.let { if (slot(it.turn) < slots) { val xs = x(slot(it.turn)); drawLine(Color.White.copy(alpha = 0.8f), Offset(xs, 0f), Offset(xs, size.height), 2f, pathEffect = dash) } }
        drawText(tm, f0(hi0), Offset(2f, y(hi0)), TextStyle(color = Color.Gray, fontSize = 9.sp))
        drawText(tm, f0(lo0), Offset(2f, y(lo0) - 14f), TextStyle(color = Color.Gray, fontSize = 9.sp))
    }
    Text("■ Bullish cycle (low→high)", color = BullGreen, fontSize = 12.sp)
    Text("■ Bearish cycle (high→low)", color = BearRed, fontSize = 12.sp)
    Text("│ gold = projected Gann/astro dates (thick = pressure) · dashed white = average-cycle turn", fontSize = 11.sp, color = Color.Gray)
}

@Composable
fun IntradayChart(c: List<Candle>, lv: List<Level>, z: List<ZoneHit>) {
    if (c.isEmpty()) { Text("No intraday candles yet (market closed or loading)", color = Color.Gray); return }
    val open = LocalTime.of(9, 15)
    Canvas(Modifier.fillMaxWidth().height(340.dp)) {
        val lo0 = c.minOf { it.l }; val hi0 = c.maxOf { it.h }; val pad = (hi0 - lo0) * 0.15 + 1
        val lo = lo0 - pad; val hi = hi0 + pad
        fun y(p: Double) = (size.height * (1 - (p - lo) / (hi - lo))).toFloat()
        fun x(slot: Long) = size.width * (slot + 0.5f) / 75f
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
        z.forEach { zz ->
            val s = Duration.between(open, zz.time).toMinutes() / 5
            drawLine(Gold.copy(alpha = if (zz.score > 1) 0.9f else 0.35f), Offset(x(s), 0f), Offset(x(s), size.height), 2f)
        }
        lv.filter { it.price in lo..hi }.forEach { drawLine(Color.Gray, Offset(0f, y(it.price)), Offset(size.width, y(it.price)), 1.5f, pathEffect = dash) }
        val w = size.width / 75f * 0.7f
        c.forEach { k ->
            val s = Duration.between(open, k.dt.toLocalTime()).toMinutes() / 5
            val col = if (k.c >= k.o) BullGreen else BearRed
            drawLine(col, Offset(x(s), y(k.h)), Offset(x(s), y(k.l)), 2f)
            drawRect(col, Offset(x(s) - w / 2, y(max(k.o, k.c))), Size(w, max(1f, abs(y(k.o) - y(k.c)))))
        }
    }
    Text("5m candles · dashed = Square-of-9 from open · gold = time zones (bright = confluence)", fontSize = 11.sp, color = Color.Gray)
}

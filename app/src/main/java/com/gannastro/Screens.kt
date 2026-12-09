package com.gannastro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

val Gold = Color(0xFFD4AF37); val Navy = Color(0xFF0B1220); val PanelBg = Color(0xFF131C30)
val BullGreen = Color(0xFF2ECC71); val BearRed = Color(0xFFE74C3C)
fun f0(x: Double) = "%,.0f".format(x); fun f1(x: Double) = "%,.1f".format(x); fun f2(x: Double) = "%,.2f".format(x)
fun biasLabel(s: Int) = when { s >= 3 -> "STRONG BULLISH"; s >= 1 -> "BULLISH"; s == 0 -> "NEUTRAL"; s >= -2 -> "BEARISH"; else -> "STRONG BEARISH" }
fun biasColor(s: Int) = if (s > 0) BullGreen else if (s < 0) BearRed else Color.Gray

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = PanelBg)) {
        Column(Modifier.padding(14.dp)) { Text(title, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp); Spacer(Modifier.height(4.dp)); content() }
    }
}

@Composable
fun Gauge(score: Int) {
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        drawRoundRect(Brush.horizontalGradient(listOf(BearRed, Color(0xFF555B6E), BullGreen)), size = size, cornerRadius = CornerRadius(7f, 7f))
        drawCircle(Color.White, 10f, Offset(size.width * ((score.coerceIn(-5, 5) + 5) / 10f), size.height / 2))
    }
}

@Composable
fun SubTabs(opts: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEachIndexed { i, o -> FilterChip(sel == i, { onSel(i) }, { Text(o) }) }
    }
}

@Composable
fun Header(s: Ui, idx: Idx, tok: String, onTok: (String) -> Unit, onPick: (Idx) -> Unit, onStart: () -> Unit) {
    var show by remember { mutableStateOf(tok.isBlank()) }
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("GANN DESK", color = Gold, fontWeight = FontWeight.Black, fontSize = 18.sp, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
            INDICES.forEach { FilterChip(idx == it, { onPick(it) }, { Text(it.name) }); Spacer(Modifier.width(6.dp)) }
            TextButton({ show = !show }) { Text("API", color = Gold) }
        }
        if (show) Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(tok, onTok, Modifier.weight(1f), label = { Text("Upstox access token") }, singleLine = true)
            Spacer(Modifier.width(8.dp)); Button(onStart) { Text("Go") }
        }
        Text(s.msg, fontSize = 11.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Desk(s: Ui, now: LocalTime, today: LocalDate) {
    val b = s.bias; val ch = s.ltp - s.open; val up = ch >= 0; val c = s.cyc
    Section("LIVE") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(f2(s.ltp), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = if (up) BullGreen else BearRed)
            Spacer(Modifier.width(10.dp))
            Text("${if (up) "▲" else "▼"} ${f1(abs(ch))} (${"%.2f".format(100 * abs(ch) / max(s.open, 1.0))}%)", color = if (up) BullGreen else BearRed)
        }
        Text("Open ${f2(s.open)}", fontSize = 12.sp, color = Color.Gray)
    }
    Section("GANN BIAS") {
        if (b == null) Text("—") else {
            Text("${biasLabel(b.score)}  (${b.score})", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = biasColor(b.score))
            Spacer(Modifier.height(6.dp)); Gauge(b.score); Spacer(Modifier.height(6.dp))
            b.notes.forEach { Text("• $it", fontSize = 13.sp) }
        }
    }
    if (c != null) {
        val col = if (c.curBull) BullGreen else BearRed
        Section("MARKET CYCLE") {
            Text("${if (c.curBull) "BULLISH" else "BEARISH"} CYCLE", color = col, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Day ${c.curDays} of avg ${if (c.curBull) c.bullDays else c.bearDays}d  ·  ${c.pct}% elapsed", fontSize = 13.sp)
            LinearProgressIndicator(progress = { c.pct.coerceAtMost(100) / 100f }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), color = col, trackColor = Color(0xFF2A3350))
            Text("Move since ${c.lastPivot.date}: ${f0(c.curPts)} pts (avg ${f0(if (c.curBull) c.bullPts else c.bearPts)})", fontSize = 13.sp)
            Text("Average-cycle turn: ${c.turn}${if (c.pct >= 85) "  ·  MATURE: reversal risk rising" else ""}", fontSize = 13.sp)
        }
    }
    Section("NEAREST CONFLUENCE (multi-anchor Square of 9)") {
        val a = s.conf.filter { it.price > s.ltp }.minByOrNull { it.price }; val d = s.conf.filter { it.price <= s.ltp }.maxByOrNull { it.price }
        Text(if (a != null) "Resistance ${f0(a.price)}  (${a.n} anchors)" else "Resistance: none in range", color = BearRed)
        Text(if (d != null) "Support ${f0(d.price)}  (${d.n} anchors)" else "Support: none in range", color = BullGreen)
    }
    Section("NEXT TIME ZONE") {
        val z = s.zones.firstOrNull { !it.time.isBefore(now) }
        Text(if (z != null) "${z.time}  ★${z.score}  ${z.label}" else "No more zones today")
    }
    Section("TODAY'S CYCLE / ASTRO") {
        val h = s.hits.firstOrNull { it.date == today }
        if (h == null) Text("No cycle confluence today") else {
            Text(if (h.score >= 3) "PRESSURE DATE (${h.score})" else "Reversal watch (${h.score})", fontWeight = FontWeight.Bold, color = Gold)
            h.reasons.forEach { Text("• $it", fontSize = 13.sp) }
        }
        s.hits.firstOrNull { it.date > today }?.let { Text("Next: ${it.date} ${it.date.dayOfWeek} (score ${it.score})", fontSize = 13.sp, color = Color.Gray) }
    }
}

fun LazyListScope.levelsTab(s: Ui) {
    item {
        Section("CONFLUENCE MAP (Open · PrevClose · PDH · PDL · Week/Month open)") {
            if (s.conf.isEmpty()) Text("No multi-anchor confluence yet")
            s.conf.forEach {
                Text("${f0(it.price)}  ×${it.n}", fontWeight = FontWeight.Bold, color = if (it.price > s.ltp) BearRed else BullGreen)
                Text(it.tags, fontSize = 11.sp, color = Color.Gray)
            }
        }
    }
    item {
        Section("SQUARE OF 9 FROM OPEN") {
            s.up.reversed().forEach { Text("${it.label}   ${f1(it.price)}", color = BearRed) }
            Text("▶ ${f2(s.ltp)}", fontWeight = FontWeight.Bold)
            s.down.forEach { Text("${it.label}   ${f1(it.price)}", color = BullGreen) }
        }
    }
}

fun LazyListScope.cyclesTab(s: Ui) {
    val c = s.cyc
    item {
        Section("CYCLE ENGINE") {
            if (c == null) Text("Needs daily history. Press Go.") else {
                Text("Bullish legs: avg ${c.bullDays}d · ${f0(c.bullPts)} pts", color = BullGreen)
                Text("Bearish legs: avg ${c.bearDays}d · ${f0(c.bearPts)} pts", color = BearRed)
                Text("Now: ${if (c.curBull) "BULLISH" else "BEARISH"} · ${c.curDays}d (${c.pct}%) · avg turn ${c.turn}", fontWeight = FontWeight.Bold, color = if (c.curBull) BullGreen else BearRed)
            }
        }
    }
    item {
        Section("RECENT CYCLES") {
            Cyc.legs(s.zz).takeLast(8).reversed().forEach { l ->
                Text("${if (l.bull) "▲" else "▼"} ${l.a.date} → ${l.b.date}   ${l.days}d   ${if (l.bull) "+" else "-"}${f0(l.pts)}", color = if (l.bull) BullGreen else BearRed, fontSize = 13.sp)
            }
        }
    }
    item { Section("CYCLE CLOCK (since major pivots)") { s.clock.forEach { Text(it.from, fontSize = 13.sp); Text("${it.days}d elapsed · ${it.next}", fontSize = 12.sp, color = Color.Gray) } } }
    items(s.hits) { h ->
        val hint = when (c?.curBull) { true -> "watch for TOP ▼"; false -> "watch for BOTTOM ▲"; null -> "" }
        Column(Modifier.padding(vertical = 6.dp)) {
            Text("${h.date} ${h.date.dayOfWeek} — ${if (h.score >= 3) "PRESSURE DATE" else "Reversal watch"} (${h.score})", fontWeight = FontWeight.Bold, color = if (h.score >= 3) Gold else Color.Unspecified)
            if (hint.isNotEmpty()) Text(hint, fontSize = 12.sp, color = if (c?.curBull == true) BearRed else BullGreen)
            Text(h.reasons.joinToString("\n"), fontSize = 12.sp, color = Color.Gray)
        }
    }
}

fun LazyListScope.fanSwing(s: Ui) {
    item {
        Section("SWING STRUCTURE (3-bar pivots, daily)") {
            val w = s.swing
            if (w == null) Text("—") else {
                Text(w.trend, fontWeight = FontWeight.Bold, color = if (w.trend.startsWith("UP")) BullGreen else if (w.trend.startsWith("DOWN")) BearRed else Color.Gray)
                Text("Highs ${f0(w.prevHigh)} → ${f0(w.lastHigh)}"); Text("Lows ${f0(w.prevLow)} → ${f0(w.lastLow)}")
            }
        }
    }
    item {
        Section("GANN FAN (today's values)") {
            val f = s.fan
            if (f == null) Text("—") else {
                Text(f.note, fontSize = 12.sp, color = Color.Gray)
                f.lines.filter { it.price > 0 }.sortedByDescending { it.price }.forEach {
                    Text("${it.label}   ${f0(it.price)}${if (it.label == "1x1") "   ◀ key angle" else ""}", fontWeight = if (it.label == "1x1") FontWeight.Bold else FontWeight.Normal, color = if (it.price > s.ltp) BearRed else BullGreen)
                }
            }
        }
    }
}

fun LazyListScope.timeTab(s: Ui, now: LocalTime) {
    items(s.zones) { z ->
        Text("${z.time}  ${if (z.time.isBefore(now)) "(past) " else ""}★${z.score}  ${z.label}", Modifier.padding(vertical = 4.dp), color = if (z.score > 1) Gold else Color.Unspecified)
    }
}

fun LazyListScope.backtestTab(s: Ui, onRun: () -> Unit) {
    item {
        Button(onRun) { Text("Run backtest") }
        Text("Dates: ~900d daily, pivots confirmed before each signal. Zones: last 4 weeks of 1-min candles.", fontSize = 12.sp, color = Color.Gray)
    }
    items(s.bt) { Text("${it.label}: n=${it.n}, hit ${"%.0f".format(it.pct)}% vs base ${"%.0f".format(it.base)}%", Modifier.padding(vertical = 4.dp)) }
}

@Composable
fun Risk(s: Ui, idx: Idx) {
    var cap by remember { mutableStateOf("1000000") }; var rp by remember { mutableStateOf("1") }
    var lot by remember(idx.name) { mutableStateOf(if (idx.name == "NIFTY") "75" else "20") }
    var long by remember { mutableStateOf(true) }
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(long, { long = true }, { Text("LONG") }); FilterChip(!long, { long = false }, { Text("SHORT") }) }
        OutlinedTextField(cap, { cap = it }, Modifier.fillMaxWidth(), label = { Text("Capital ₹") }, singleLine = true)
        OutlinedTextField(rp, { rp = it }, Modifier.fillMaxWidth(), label = { Text("Risk % per trade") }, singleLine = true)
        OutlinedTextField(lot, { lot = it }, Modifier.fillMaxWidth(), label = { Text("Lot size (verify with exchange)") }, singleLine = true)
        val entry = s.ltp; val stop = (if (long) s.down else s.up).firstOrNull()?.price
        val tg = (if (long) s.up else s.down).take(3)
        if (entry > 0 && stop != null) {
            val risk = abs(entry - stop); val ls = lot.toDoubleOrNull() ?: 1.0
            val amt = (cap.toDoubleOrNull() ?: 0.0) * (rp.toDoubleOrNull() ?: 0.0) / 100
            val lots = floor(amt / (risk * ls)).toInt()
            Section("TRADE PLAN (stop = next Gann level against you)") {
                Text("Entry ${f1(entry)}   Stop ${f1(stop)}   Risk ${f1(risk)} pts")
                Text("Per lot risk ₹${f0(risk * ls)}  ·  Size: $lots lots (risk ₹${f0(lots * risk * ls)})", fontWeight = FontWeight.Bold)
                tg.forEach { Text("${it.label}  ${f1(it.price)}   R:R ${"%.1f".format(abs(it.price - entry) / risk)}", color = if (long) BullGreen else BearRed) }
                Text("Index points x lot size = futures-equivalent P&L; options differ.", fontSize = 11.sp, color = Color.Gray)
            }
        } else Text("Press Go to start the live feed and build a plan.", color = Color.Gray)
    }
}

@Composable
fun App(vm: VM = viewModel()) {
    val s by vm.ui.collectAsState(); val tok by vm.token.collectAsState(); val idx by vm.index.collectAsState()
    var tab by remember { mutableIntStateOf(0) }; var chartSub by remember { mutableIntStateOf(0) }; var toolSub by remember { mutableIntStateOf(0) }
    val now = LocalTime.now(IST); val today = LocalDate.now(IST)
    val tabs = listOf("Desk" to "◉", "Charts" to "▤", "Levels" to "☰", "Cycles" to "◐", "Tools" to "⚙")
    Scaffold(containerColor = Navy, bottomBar = {
        NavigationBar(containerColor = PanelBg) {
            tabs.forEachIndexed { i, (n, g) ->
                NavigationBarItem(tab == i, { tab = i }, { Text(g, fontSize = 18.sp) }, label = { Text(n, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold, indicatorColor = Color(0xFF2A3350),
                        unselectedIconColor = Color.Gray, unselectedTextColor = Color.Gray))
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 12.dp)) {
            Header(s, idx, tok, { vm.setToken(it) }, { vm.pick(it) }, { vm.start() })
            if (tab == 1) SubTabs(listOf("Cycle (Daily)", "Intraday"), chartSub) { chartSub = it }
            if (tab == 4) SubTabs(listOf("Fan·Swing", "Time zones", "Risk", "Backtest"), toolSub) { toolSub = it }
            LazyColumn(Modifier.padding(top = 4.dp)) {
                when (tab) {
                    0 -> item { Desk(s, now, today) }
                    1 -> if (chartSub == 0) item { Section("CYCLE CHART · DAILY") { CycleChart(s.daily, s.zz, s.hits, s.cyc, today) } }
                         else item { Section("INTRADAY · 5m") { IntradayChart(s.candles, s.all, s.zones) } }
                    2 -> levelsTab(s)
                    3 -> cyclesTab(s)
                    else -> when (toolSub) {
                        0 -> fanSwing(s)
                        1 -> timeTab(s, now)
                        2 -> item { Risk(s, idx) }
                        else -> backtestTab(s) { vm.backtest() }
                    }
                }
            }
        }
    }
}

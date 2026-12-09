package com.gannastro

import android.Manifest
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

data class Idx(val name: String, val key: String)
val INDICES = listOf(Idx("NIFTY", "NSE_INDEX|Nifty 50"), Idx("SENSEX", "BSE_INDEX|SENSEX"))

data class Ui(
    val msg: String = "Paste Upstox access token, then Go",
    val ltp: Double = 0.0, val open: Double = 0.0,
    val up: List<Level> = emptyList(), val down: List<Level> = emptyList(), val all: List<Level> = emptyList(),
    val hits: List<DateHit> = emptyList(), val zones: List<ZoneHit> = emptyList(),
    val candles: List<Candle> = emptyList(), val bt: List<BtRow> = emptyList(),
    val conf: List<Conf> = emptyList(), val swing: Swing? = null, val fan: FanPack? = null,
    val clock: List<Clock> = emptyList(), val bias: Bias? = null,
    val daily: List<Candle> = emptyList(), val zz: List<Pivot> = emptyList(), val cyc: CycleStats? = null
)

class VM(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("gann", 0)
    val ui = MutableStateFlow(Ui())
    val token = MutableStateFlow(prefs.getString("t", "") ?: "")
    val index = MutableStateFlow(INDICES[0])
    private var job: Job? = null
    private val fired = mutableSetOf<String>()

    fun setToken(t: String) { token.value = t; prefs.edit().putString("t", t).apply() }
    fun pick(i: Idx) { index.value = i; start() }

    private fun alert(id: String, title: String, text: String) {
        if (fired.add(id)) Notifier.send(getApplication(), id.hashCode(), title, text)
    }

    fun backtest() {
        if (token.value.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val api = Upstox { token.value }; val key = index.value.key
            try {
                ui.update { it.copy(msg = "Backtesting…") }
                val rows = Backtest.dates(api.daily(key)) + Backtest.zones(api.minutes(key))
                ui.update { it.copy(bt = rows, msg = "Backtest done: ${index.value.name}") }
            } catch (e: Exception) { ui.update { it.copy(msg = "Backtest error: ${e.message}") } }
        }
    }

    fun start() {
        job?.cancel()
        if (token.value.isBlank()) return
        job = viewModelScope.launch(Dispatchers.IO) {
            val api = Upstox { token.value }; val idx = index.value; val key = idx.key
            val feed = Feed { token.value }
            val ws = AtomicReference<Double?>(null)
            try {
                ui.update { it.copy(msg = "Loading history…") }
                val today = LocalDate.now(IST)
                val daily = api.daily(key)
                val piv = Gann.pivots(daily)
                val zz = Cyc.zigzag(piv)
                val hits = Gann.dateHits(piv, today, 120)
                val sw = Inst.swing(daily); val fp = Inst.fan(daily); val clk = Inst.clock(piv, today)
                val extra = mutableMapOf<String, Double>()
                daily.lastOrNull { it.dt.toLocalDate() < today }?.let { extra["PrevClose"] = it.c; extra["PDH"] = it.h; extra["PDL"] = it.l }
                daily.firstOrNull { it.dt.toLocalDate() >= today.withDayOfMonth(1) }?.let { extra["MonthOpen"] = it.o }
                daily.firstOrNull { it.dt.toLocalDate() >= today.with(java.time.DayOfWeek.MONDAY) }?.let { extra["WeekOpen"] = it.o }
                val todayScore = hits.firstOrNull { it.date == today }?.score ?: 0
                ui.update { it.copy(hits = hits, swing = sw, fan = fp, clock = clk, daily = daily.takeLast(260), zz = zz) }
                hits.firstOrNull { it.date == today && it.score >= 3 }
                    ?.let { alert("$today ${idx.name} pressure", "${idx.name} PRESSURE DATE", it.reasons.joinToString()) }
                try { feed.start(key, { ws.set(it) }, { ws.set(null) }) } catch (_: Exception) {}
                var intr = emptyList<Candle>(); var n = 0; var prev = 0.0
                while (isActive) {
                    if (n % 60 == 0) intr = api.intraday(key)
                    val w = ws.get(); val ltp = w ?: api.ltp(key)
                    val open = intr.firstOrNull()?.o ?: ltp
                    val lv = Gann.sq9(open); val zones = Gann.timeZones(intr)
                    val conf = Inst.confluence(extra + ("Open" to open), ltp)
                    val bias = Inst.bias(ltp, open, sw, fp, todayScore, conf.firstOrNull())
                    val cyc = Cyc.stats(zz, ltp, today)
                    val now = LocalTime.now(IST)
                    if (prev > 0) for (l in lv) if ((prev < l.price && ltp >= l.price) || (prev > l.price && ltp <= l.price))
                        alert("$today ${idx.name} ${l.label}", "${idx.name} hit Gann ${l.label}", "%.1f".format(l.price))
                    for (c in conf) if (abs(c.price - ltp) <= ltp * 0.0003)
                        alert("$today ${idx.name} conf ${c.price.toInt()}", "${idx.name} at confluence ${c.price.toInt()}", c.tags.take(120))
                    for (z in zones) if (!z.time.isBefore(now) && Duration.between(now, z.time).toMinutes() <= 2)
                        alert("$today ${idx.name} ${z.time}", "${idx.name} time-reversal zone ${z.time}", z.label)
                    prev = ltp
                    ui.update {
                        it.copy(msg = "Live ${idx.name} · ${if (w != null) "WebSocket" else "REST"}", ltp = ltp, open = open, all = lv,
                            up = lv.filter { l -> l.price > ltp }.sortedBy { l -> l.price }.take(5),
                            down = lv.filter { l -> l.price < ltp }.sortedByDescending { l -> l.price }.take(5),
                            zones = zones, candles = Gann.agg(intr, 5), conf = conf, bias = bias, cyc = cyc)
                    }
                    delay(1000); n++
                }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { ui.update { it.copy(msg = "Error: ${e.message}") }
            } finally { feed.stop() }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Navy.toArgb()), navigationBarStyle = SystemBarStyle.dark(Navy.toArgb()))
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 33)
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, onPrimary = Navy, background = Navy, surface = Navy,
                onSurface = Color(0xFFE6E9F0), secondaryContainer = Color(0xFF2A3350))) {
                Surface(color = Navy) { App() }
            }
        }
    }
}

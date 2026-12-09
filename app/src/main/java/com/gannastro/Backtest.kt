package com.gannastro

import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class BtRow(val label: String, val n: Int, val hits: Int, val base: Double) {
    val pct get() = if (n == 0) 0.0 else 100.0 * hits / n
}

object Backtest {
    /** Did a swing high/low (8-bar fractal) fall within +-1 trading day of days that scored >= t? Pivots used were confirmed before the signal. */
    fun dates(c: List<Candle>): List<BtRow> {
        val piv = Gann.pivots(c).sortedBy { it.date }
        val pset = piv.map { it.date }.toSet()
        val days = c.map { it.dt.toLocalDate() }
        val res = mutableListOf<Pair<Int, Boolean>>()
        for (i in 80 until days.size - 2) {
            val d = days[i]
            val known = piv.filter { it.date <= d.minusDays(14) }.takeLast(14)
            var s = 0
            for (cy in Gann.CYCLES) s += known.count {
                val k = ChronoUnit.DAYS.between(it.date, d)
                k == cy.toLong() || (d.dayOfWeek == DayOfWeek.MONDAY && (k == cy + 1L || k == cy + 2L))
            }
            s += Gann.astro(d).size
            res += s to days.subList(i - 1, i + 2).any { it in pset }
        }
        if (res.isEmpty()) return emptyList()
        val base = 100.0 * res.count { it.second } / res.size
        return listOf(0, 2, 3, 4).map { t ->
            val g = res.filter { it.first >= t }
            BtRow(if (t == 0) "Dates: all days" else "Dates: score >= $t", g.size, g.count { it.second }, base)
        }
    }

    /** Do session highs/lows land within +-5 min of the static time zones more often than chance? */
    fun zones(m: List<Candle>): List<BtRow> {
        val open = LocalTime.of(9, 15)
        val stat = listOf(30, 45, 60, 90, 120, 180, 270) + (1..7).map { 375 * it / 8 }
        fun near(min: Long) = stat.any { abs(it - min) <= 5 }
        val cover = 100.0 * (0..375).count { near(it.toLong()) } / 376
        var n = 0; var h = 0
        for ((_, g) in m.groupBy { it.dt.toLocalDate() }) {
            if (g.size < 200) continue
            for (x in listOf(g.maxByOrNull { it.h }!!, g.minByOrNull { it.l }!!)) {
                n++; if (near(Duration.between(open, x.dt.toLocalTime()).toMinutes())) h++
            }
        }
        return listOf(BtRow("Zones: HOD/LOD within 5m of static zone", n, h, cover))
    }
}

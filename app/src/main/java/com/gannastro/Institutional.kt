package com.gannastro

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class Conf(val price: Double, val n: Int, val tags: String)
data class FanLine(val label: String, val price: Double)
data class FanPack(val lines: List<FanLine>, val fromLow: Boolean, val l11: Double, val note: String)
data class Swing(val trend: String, val lastHigh: Double, val prevHigh: Double, val lastLow: Double, val prevLow: Double)
data class Clock(val from: String, val days: Long, val next: String)
data class Bias(val score: Int, val notes: List<String>)

object Inst {
    /** Square-of-9 levels from several anchors; clusters where >=2 different anchors agree (within 0.08%). */
    fun confluence(anchors: Map<String, Double>, ltp: Double): List<Conf> {
        val pts = mutableListOf<Triple<Double, String, String>>()
        for ((nm, a) in anchors) { pts += Triple(a, nm, nm); for (l in Gann.sq9(a)) pts += Triple(l.price, nm, "$nm ${l.label}") }
        if (pts.isEmpty()) return emptyList()
        pts.sortBy { it.first }
        val out = mutableListOf<Conf>(); var g = mutableListOf(pts[0])
        fun flush() {
            val k = g.map { it.second }.distinct().size
            if (k >= 2) out += Conf(g.map { it.first }.average(), k, g.joinToString(" · ") { it.third })
        }
        for (p in pts.drop(1)) { if (p.first - g.last().first <= ltp * 0.0008) g += p else { flush(); g = mutableListOf(p) } }
        flush()
        return out.sortedBy { abs(it.price - ltp) }.take(10)
    }

    /** Gann angles from the most recent major swing (120-bar extreme); 1x1 scaled by the swing's own price/time ratio. */
    fun fan(c: List<Candle>): FanPack? {
        val w = c.takeLast(120); if (w.size < 20) return null
        val hi = w.indices.maxByOrNull { w[it].h }!!; val lo = w.indices.minByOrNull { w[it].l }!!
        if (hi == lo) return null
        val fromLow = lo > hi
        val s = (w[hi].h - w[lo].l) / abs(hi - lo)
        val idx = if (fromLow) lo else hi; val bars = w.size - 1 - idx
        val anchor = if (fromLow) w[lo].l else w[hi].h; val dir = if (fromLow) 1 else -1
        val rs = listOf(1 to 8, 1 to 4, 1 to 3, 1 to 2, 1 to 1, 2 to 1, 3 to 1, 4 to 1, 8 to 1)
        val lines = rs.map { (p, t) -> FanLine("${p}x$t", anchor + dir * s * p / t * bars) }
        return FanPack(lines, fromLow, anchor + dir * s * bars,
            "Fan from swing ${if (fromLow) "low" else "high"} ${"%.0f".format(anchor)}, $bars bars ago · 1x1 = ${"%.1f".format(s)} pts/bar")
    }

    /** Gann-style swing structure from 3-bar pivots: HH/HL, LH/LL or range. */
    fun swing(c: List<Candle>): Swing? {
        val p = Gann.pivots(c, 3).sortedBy { it.date }
        val hs = p.filter { it.high }.takeLast(2); val ls = p.filter { !it.high }.takeLast(2)
        if (hs.size < 2 || ls.size < 2) return null
        val t = when {
            hs[1].price > hs[0].price && ls[1].price > ls[0].price -> "UPTREND (HH/HL)"
            hs[1].price < hs[0].price && ls[1].price < ls[0].price -> "DOWNTREND (LH/LL)"
            else -> "RANGE / TRANSITION"
        }
        return Swing(t, hs[1].price, hs[0].price, ls[1].price, ls[0].price)
    }

    /** Days since last major high/low and the next Gann cycle date from each. */
    fun clock(piv: List<Pivot>, today: LocalDate): List<Clock> {
        val s = piv.sortedBy { it.date }
        return listOfNotNull(s.lastOrNull { it.high }, s.lastOrNull { !it.high }).map { p ->
            val d = ChronoUnit.DAYS.between(p.date, today); val nx = Gann.CYCLES.firstOrNull { it > d }
            Clock("${if (p.high) "High" else "Low"} ${p.date} @ ${"%.0f".format(p.price)}", d,
                if (nx != null) "next ${nx}d on ${p.date.plusDays(nx.toLong())} (in ${nx - d}d)" else "past 360d")
        }
    }

    fun bias(ltp: Double, open: Double, sw: Swing?, f: FanPack?, todayScore: Int, near: Conf?): Bias {
        var s = 0; val n = mutableListOf<String>()
        if (sw != null) {
            if (sw.trend.startsWith("UP")) { s += 2; n += "Swing structure: higher highs / higher lows" }
            else if (sw.trend.startsWith("DOWN")) { s -= 2; n += "Swing structure: lower highs / lower lows" }
            else n += "Swing structure: range / transition"
        }
        if (ltp > open) { s += 1; n += "Above today's open" } else { s -= 1; n += "Below today's open" }
        if (f != null) { val bull = ltp >= f.l11; s += if (bull) 1 else -1; n += if (bull) "Above the 1x1 Gann angle" else "Below the 1x1 Gann angle" }
        if (todayScore >= 2) n += "Cycle/astro reversal-risk date (score $todayScore): trend signals less reliable"
        if (near != null && abs(near.price - ltp) <= ltp * 0.001) n += "At confluence ${"%.0f".format(near.price)}: expect a reaction"
        return Bias(s, n)
    }
}

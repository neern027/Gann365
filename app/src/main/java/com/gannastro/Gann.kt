package com.gannastro

import java.time.*
import kotlin.math.*

data class Candle(val dt: LocalDateTime, val o: Double, val h: Double, val l: Double, val c: Double)
data class Pivot(val date: LocalDate, val price: Double, val high: Boolean)
data class DateHit(val date: LocalDate, val score: Int, val reasons: List<String>)
data class Level(val label: String, val price: Double)
data class ZoneHit(val time: LocalTime, val label: String, val score: Int)

object Gann {
    val CYCLES = intArrayOf(30, 45, 60, 90, 120, 144, 180, 270, 360) // calendar days
    const val SYN = 29.530588853

    /** Swing highs/lows (n bars each side) from daily candles. */
    fun pivots(c: List<Candle>, n: Int = 8): List<Pivot> {
        val out = mutableListOf<Pivot>()
        for (i in n until c.size - n) {
            val w = c.subList(i - n, i + n + 1)
            if (c[i].h >= w.maxOf { it.h }) out += Pivot(c[i].dt.toLocalDate(), c[i].h, true)
            if (c[i].l <= w.minOf { it.l }) out += Pivot(c[i].dt.toLocalDate(), c[i].l, false)
        }
        return out
    }

    fun moonAge(d: LocalDate): Double {
        val x = (d.toEpochDay() + 0.5 - 10962.76) % SYN   // ref new moon 2000-01-06 18:14 UTC
        return if (x < 0) x + SYN else x
    }

    fun sunLon(d: LocalDate): Double {          // tropical longitude, ~0.01° accuracy
        val n = d.toEpochDay() + 0.5 - 10957.5
        val g = Math.toRadians((357.528 + 0.9856003 * n) % 360)
        val l = (280.460 + 0.9856474 * n + 1.915 * sin(g) + 0.020 * sin(2 * g)) % 360
        return if (l < 0) l + 360 else l
    }

    /** Astro flags: New/Full Moon, Sun on a 45° multiple (Gann's seasonal/cardinal dates). */
    fun astro(d: LocalDate): List<String> {
        val r = mutableListOf<String>()
        val a = moonAge(d)
        if (a < 0.75 || a > SYN - 0.75) r += "New Moon"
        if (abs(a - SYN / 2) < 0.75) r += "Full Moon"
        val s = sunLon(d); val m = s % 45
        if (m < 0.5 || m > 44.5) r += "Sun at ${(s / 45).roundToInt() * 45 % 360}°"
        r += Astro.flags(d)
        return r
    }

    /** Gann cycle dates from recent pivots + astro confluence. score>=3 = pressure date, 2 = reversal watch. */
    fun dateHits(piv: List<Pivot>, from: LocalDate, days: Int): List<DateHit> {
        val recent = piv.sortedBy { it.date }.takeLast(14)
        val map = sortedMapOf<LocalDate, MutableList<String>>()
        fun add(d0: LocalDate, s: String) {
            var d = d0
            while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1)
            if (!d.isBefore(from) && !d.isAfter(from.plusDays(days.toLong()))) map.getOrPut(d) { mutableListOf() }.add(s)
        }
        for (p in recent) for (cy in CYCLES)
            add(p.date.plusDays(cy.toLong()), "${cy}d from ${if (p.high) "high" else "low"} ${p.date}")
        for (i in 0..days) { val d = from.plusDays(i.toLong()); astro(d).forEach { add(d, it) } }
        return map.map { DateHit(it.key, it.value.distinct().size, it.value.distinct()) }.filter { it.score >= 2 }
    }

    /** Square-of-9 levels around a price: 45/90/180/270/360/540/720 degrees up and down. */
    fun sq9(price: Double): List<Level> {
        val r = sqrt(price)
        val st = listOf(0.125 to "45°", 0.25 to "90°", 0.5 to "180°", 0.75 to "270°", 1.0 to "360°", 1.5 to "540°", 2.0 to "720°")
        return st.map { Level("+${it.second}", (r + it.first).pow(2)) } + st.map { Level("-${it.second}", (r - it.first).pow(2)) }
    }

    /** Intraday time-reversal zones: open+Gann minutes, 1/8 session divisions, HOD/LOD + 45/90/135/180 min; clustered. */
    fun timeZones(c: List<Candle>): List<ZoneHit> {
        val open = LocalTime.of(9, 15); val close = LocalTime.of(15, 30)
        val raw = mutableListOf<ZoneHit>()
        for (m in intArrayOf(30, 45, 60, 90, 120, 180, 270)) raw += ZoneHit(open.plusMinutes(m.toLong()), "Open+${m}m", 1)
        for (k in 1..7) raw += ZoneHit(open.plusSeconds(375 * 60L * k / 8), "Session $k/8", 1)
        if (c.isNotEmpty()) {
            val hod = c.maxByOrNull { it.h }!!; val lod = c.minByOrNull { it.l }!!
            for ((cd, nm) in listOf(hod to "HOD", lod to "LOD")) for (m in intArrayOf(45, 90, 135, 180))
                raw += ZoneHit(cd.dt.toLocalTime().plusMinutes(m.toLong()), "$nm+${m}m", 1)
        }
        val s = raw.filter { it.time.isAfter(open) && it.time.isBefore(close) }.sortedBy { it.time }
        fun merge(g: List<ZoneHit>) = ZoneHit(g.first().time, g.joinToString(", ") { it.label }, g.size)
        val res = mutableListOf<ZoneHit>(); var cur = mutableListOf<ZoneHit>()
        for (z in s) {
            if (cur.isNotEmpty() && Duration.between(cur.last().time, z.time).toMinutes() > 7) { res += merge(cur); cur = mutableListOf() }
            cur += z
        }
        if (cur.isNotEmpty()) res += merge(cur)
        return res
    }

    /** Aggregate 1-minute candles into m-minute candles anchored at 09:15. */
    fun agg(c: List<Candle>, m: Int): List<Candle> =
        c.groupBy { Duration.between(it.dt.toLocalDate().atTime(9, 15), it.dt).toMinutes() / m }.toSortedMap().values
            .map { g -> Candle(g.first().dt, g.first().o, g.maxOf { it.h }, g.minOf { it.l }, g.last().c) }
}

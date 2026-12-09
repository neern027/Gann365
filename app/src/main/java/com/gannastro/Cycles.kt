package com.gannastro

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class Leg(val a: Pivot, val b: Pivot) {
    val bull get() = !a.high
    val days get() = ChronoUnit.DAYS.between(a.date, b.date)
    val pts get() = abs(b.price - a.price)
}
data class CycleStats(
    val bullDays: Int, val bearDays: Int, val bullPts: Double, val bearPts: Double,
    val curBull: Boolean, val curDays: Long, val curPts: Double, val pct: Int,
    val turn: LocalDate, val lastPivot: Pivot
)

object Cyc {
    /** Alternating high/low swing sequence (keeps the extreme when two same-type pivots are adjacent). */
    fun zigzag(piv: List<Pivot>): List<Pivot> {
        val out = mutableListOf<Pivot>()
        for (p in piv.sortedBy { it.date }) {
            val l = out.lastOrNull()
            if (l == null || l.high != p.high) out += p
            else if ((p.high && p.price > l.price) || (!p.high && p.price < l.price)) out[out.size - 1] = p
        }
        return out
    }

    fun legs(z: List<Pivot>): List<Leg> = z.zipWithNext { a, b -> Leg(a, b) }

    fun stats(z: List<Pivot>, ltp: Double, today: LocalDate): CycleStats? {
        if (z.size < 4) return null
        val legs = legs(z)
        val bu = legs.filter { it.bull }; val be = legs.filter { !it.bull }
        if (bu.isEmpty() || be.isEmpty()) return null
        val last = z.last(); val curBull = !last.high
        val avgBu = bu.map { it.days }.average(); val avgBe = be.map { it.days }.average()
        val cur = ChronoUnit.DAYS.between(last.date, today)
        val avg = if (curBull) avgBu else avgBe
        return CycleStats(
            avgBu.roundToInt(), avgBe.roundToInt(), bu.map { it.pts }.average(), be.map { it.pts }.average(),
            curBull, cur, abs(ltp - last.price), (100 * cur / avg).roundToInt().coerceAtMost(200),
            last.date.plusDays(avg.roundToLong()), last
        )
    }
}

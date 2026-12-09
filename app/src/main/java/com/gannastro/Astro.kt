package com.gannastro

import java.time.LocalDate
import kotlin.math.*

/** Low-precision planetary positions (Schlyter Keplerian elements, ~0.5-1 deg, tropical, geocentric). */
object Astro {
    private class El(val n0: Double, val n1: Double, val i0: Double, val i1: Double, val w0: Double, val w1: Double,
                      val a: Double, val e0: Double, val e1: Double, val m0: Double, val m1: Double)
    private val EL = mapOf(
        "Mercury" to El(48.3313, 3.24587e-5, 7.0047, 5.00e-8, 29.1241, 1.01444e-5, 0.387098, 0.205635, 5.59e-10, 168.6562, 4.0923344368),
        "Venus" to El(76.6799, 2.46590e-5, 3.3946, 2.75e-8, 54.8910, 1.38374e-5, 0.723330, 0.006773, -1.302e-9, 48.0052, 1.6021302244),
        "Mars" to El(49.5574, 2.11081e-5, 1.8497, -1.78e-8, 286.5016, 2.92961e-5, 1.523688, 0.093405, 2.516e-9, 18.6021, 0.5240207766),
        "Jupiter" to El(100.4542, 2.76854e-5, 1.3030, -1.557e-7, 273.8777, 1.64505e-5, 5.20256, 0.048498, 4.469e-9, 19.8950, 0.0830853001),
        "Saturn" to El(113.6634, 2.38980e-5, 2.4886, -1.081e-7, 339.3939, 2.97661e-5, 9.55475, 0.055546, -9.499e-9, 316.9670, 0.0334442282)
    )
    private val names = listOf("Mercury", "Venus", "Mars", "Jupiter", "Saturn")
    private fun rad(x: Double) = Math.toRadians(x)
    private fun day(d: LocalDate) = d.toEpochDay() - 10956 + 0.5

    private fun kepler(m: Double, e: Double): Double {
        var x = m + e * sin(m) * (1 + e * cos(m))
        repeat(6) { x -= (x - e * sin(x) - m) / (1 - e * cos(x)) }
        return x
    }

    private fun helio(el: El, d: Double): DoubleArray {
        val e = el.e0 + el.e1 * d
        val ea = kepler(rad((el.m0 + el.m1 * d) % 360), e)
        val xv = el.a * (cos(ea) - e); val yv = el.a * sqrt(1 - e * e) * sin(ea)
        val u = atan2(yv, xv) + rad(el.w0 + el.w1 * d); val r = hypot(xv, yv)
        val n = rad(el.n0 + el.n1 * d); val i = rad(el.i0 + el.i1 * d)
        return doubleArrayOf(r * (cos(n) * cos(u) - sin(n) * sin(u) * cos(i)), r * (sin(n) * cos(u) + cos(n) * sin(u) * cos(i)), r * sin(u) * sin(i))
    }

    private fun earth(d: Double): DoubleArray {
        val e = 0.016709 - 1.151e-9 * d
        val ea = kepler(rad((356.0470 + 0.9856002585 * d) % 360), e)
        val xv = cos(ea) - e; val yv = sqrt(1 - e * e) * sin(ea)
        val u = atan2(yv, xv) + rad(282.9404 + 4.70935e-5 * d); val r = hypot(xv, yv)
        return doubleArrayOf(-r * cos(u), -r * sin(u))
    }

    fun geoLon(name: String, date: LocalDate): Double {
        val d = day(date); val p = helio(EL[name]!!, d); val e = earth(d)
        return (Math.toDegrees(atan2(p[1] - e[1], p[0] - e[0])) + 360) % 360
    }

    private fun sep(a: Double, b: Double): Double { var x = abs(a - b) % 360; if (x > 180) x = 360 - x; return x }

    /** Planetary stations, Mars/Jupiter/Saturn hard aspects, eclipse windows. */
    fun flags(date: LocalDate): List<String> {
        val r = mutableListOf<String>()
        val lon = names.associateWith { geoLon(it, date) }
        for (n in names) {
            val a = geoLon(n, date.minusDays(1)); val c = geoLon(n, date.plusDays(1)); val b = lon[n]!!
            val v1 = (b - a + 540) % 360 - 180; val v2 = (c - b + 540) % 360 - 180
            if (v1 > 0 && v2 <= 0) r += "$n stations retrograde"
            if (v1 < 0 && v2 >= 0) r += "$n stations direct"
        }
        val hard = listOf("Mars", "Jupiter", "Saturn")
        for (i in hard.indices) for (j in i + 1 until hard.size) for (ang in intArrayOf(0, 90, 180)) {
            val s = sep(lon[hard[i]]!!, lon[hard[j]]!!)
            if (abs(s - ang) < 1.5) r += "${hard[i]}-${hard[j]} $ang°"
        }
        val age = Gann.moonAge(date)
        val syzygy = age < 0.75 || age > Gann.SYN - 0.75 || abs(age - Gann.SYN / 2) < 0.75
        val node = (125.0445 - 0.0529538 * (date.toEpochDay() + 0.5 - 10957.5)).let { ((it % 360) + 360) % 360 }
        val sun = Gann.sunLon(date)
        if (syzygy && (sep(sun, node) < 16 || sep(sun, node + 180) < 16)) r += "Eclipse window"
        return r
    }
}

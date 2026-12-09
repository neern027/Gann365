package com.gannastro

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.*

val IST: ZoneId = ZoneId.of("Asia/Kolkata")

/** REST polling client. Upgrade path: v3 market-data-feed WebSocket (protobuf) for true tick streaming. */
class Upstox(private val token: () -> String) {
    private val http = OkHttpClient()

    private fun get(u: HttpUrl): JSONObject {
        val r = Request.Builder().url(u).header("Authorization", "Bearer ${token()}").header("Accept", "application/json").build()
        http.newCall(r).execute().use {
            val body = it.body?.string().orEmpty()
            if (!it.isSuccessful) error("HTTP ${it.code} ${body.take(120)}")
            return JSONObject(body)
        }
    }

    fun ltp(key: String): Double {
        val u = "https://api.upstox.com/v2/market-quote/ltp".toHttpUrl().newBuilder().addQueryParameter("instrument_key", key).build()
        val d = get(u).getJSONObject("data")
        return d.getJSONObject(d.keys().next()).getDouble("last_price")
    }

    private fun parse(a: JSONArray) = (0 until a.length()).map {
        val c = a.getJSONArray(it)
        Candle(OffsetDateTime.parse(c.getString(0)).toLocalDateTime(), c.getDouble(1), c.getDouble(2), c.getDouble(3), c.getDouble(4))
    }.sortedBy { it.dt }

    fun daily(key: String): List<Candle> {
        val to = LocalDate.now(IST); val from = to.minusDays(900)
        val u = "https://api.upstox.com/v2/historical-candle".toHttpUrl().newBuilder()
            .addPathSegment(key).addPathSegment("day").addPathSegment("$to").addPathSegment("$from").build()
        return parse(get(u).getJSONObject("data").getJSONArray("candles"))
    }

    fun intraday(key: String): List<Candle> {
        val u = "https://api.upstox.com/v2/historical-candle/intraday".toHttpUrl().newBuilder()
            .addPathSegment(key).addPathSegment("1minute").build()
        return parse(get(u).getJSONObject("data").getJSONArray("candles"))
    }

    /** Last ~4 weeks of 1-minute candles (API allows 1 month per call). */
    fun minutes(key: String): List<Candle> {
        val to = LocalDate.now(IST); val from = to.minusDays(28)
        val u = "https://api.upstox.com/v2/historical-candle".toHttpUrl().newBuilder()
            .addPathSegment(key).addPathSegment("1minute").addPathSegment("$to").addPathSegment("$from").build()
        return parse(get(u).getJSONObject("data").getJSONArray("candles"))
    }
}

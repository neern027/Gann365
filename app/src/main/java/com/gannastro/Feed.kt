package com.gannastro

import okhttp3.*
import okio.ByteString
import org.json.JSONObject

/** Upstox v3 market-data WebSocket (protobuf, ltpc mode) with a tiny hand-rolled protobuf reader. */
class Feed(private val token: () -> String) {
    private val http = OkHttpClient()
    private var ws: WebSocket? = null

    fun start(key: String, onLtp: (Double) -> Unit, onFail: () -> Unit) {
        val r = Request.Builder().url("https://api.upstox.com/v3/feed/market-data-feed/authorize")
            .header("Authorization", "Bearer ${token()}").header("Accept", "application/json").build()
        val uri = http.newCall(r).execute().use {
            JSONObject(it.body!!.string()).getJSONObject("data").getString("authorized_redirect_uri")
        }
        ws = http.newWebSocket(Request.Builder().url(uri).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val sub = """{"guid":"gann1","method":"sub","data":{"mode":"ltpc","instrumentKeys":["$key"]}}"""
                webSocket.send(ByteString.of(*sub.toByteArray()))
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { Proto.ltp(bytes.toByteArray(), key)?.let(onLtp) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { onFail() }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { onFail() }
        })
    }

    fun stop() { ws?.cancel() }
}

object Proto {
    fun parse(b: ByteArray): List<Triple<Int, Int, Any>> {
        val out = mutableListOf<Triple<Int, Int, Any>>(); var p = 0
        fun varint(): Long { var r = 0L; var s = 0; while (true) { val x = b[p++].toInt(); r = r or ((x and 0x7f).toLong() shl s); if (x and 0x80 == 0) break; s += 7 }; return r }
        try {
            while (p < b.size) {
                val tag = varint(); val f = (tag shr 3).toInt()
                when ((tag and 7).toInt()) {
                    0 -> out += Triple(f, 0, varint())
                    1 -> { var v = 0L; for (i in 7 downTo 0) v = (v shl 8) or (b[p + i].toLong() and 0xff); p += 8; out += Triple(f, 1, v) }
                    2 -> { val n = varint().toInt(); out += Triple(f, 2, b.copyOfRange(p, p + n)); p += n }
                    5 -> { p += 4; out += Triple(f, 5, 0L) }
                    else -> return out
                }
            }
        } catch (_: Exception) {}
        return out
    }

    /** FeedResponse.feeds (field 2, map entry: key=1, Feed=2) -> Feed.ltpc (1) -> LTPC.ltp (1, double). */
    fun ltp(msg: ByteArray, key: String): Double? {
        for ((f, _, v) in parse(msg)) {
            if (f != 2 || v !is ByteArray) continue
            val e = parse(v)
            val k = e.firstOrNull { it.first == 1 }?.third as? ByteArray ?: continue
            if (String(k) != key) continue
            val feed = e.firstOrNull { it.first == 2 }?.third as? ByteArray ?: continue
            val ltpc = parse(feed).firstOrNull { it.first == 1 }?.third as? ByteArray ?: continue
            val d = parse(ltpc).firstOrNull { it.first == 1 }?.third as? Long ?: continue
            return java.lang.Double.longBitsToDouble(d)
        }
        return null
    }
}

package com.motly.scl

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Synced lyrics from LRCLib, the same public source the desktop client uses. */
object Lyrics {
    private const val BASE = "https://lrclib.net/api"

    fun fetch(artist: String, title: String, durationSec: Long): Pair<List<Pair<Long, String>>, String>? {
        val direct = get("$BASE/get?artist_name=${enc(artist)}&track_name=${enc(title)}&duration=$durationSec")
        if (direct != null) {
            try {
                parse(org.json.JSONObject(direct))?.let { return it }
            } catch (ignored: Exception) {
            }
        }
        val search = get("$BASE/search?artist_name=${enc(artist)}&track_name=${enc(title)}")
        if (search == null) return null
        val arr = try {
            org.json.JSONArray(search)
        } catch (e: Exception) {
            return null
        }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            parse(o)?.let { return it }
        }
        return null
    }

    private fun parse(o: JSONObject): Pair<List<Pair<Long, String>>, String>? {
        val synced = o.optString("syncedLyrics", "")
        val plain = o.optString("plainLyrics", "")
        if (synced.isEmpty() && plain.isEmpty()) return null
        val timed = ArrayList<Pair<Long, String>>()
        if (synced.isNotEmpty()) {
            val re = Regex("\\[(\\d+):(\\d+)(?:[.:](\\d+))?]")
            for (raw in synced.split("\n")) {
                val marks = re.findAll(raw).toList()
                if (marks.isEmpty()) continue
                val text = raw.substring(marks.last().range.last + 1).trim()
                if (text.isEmpty()) continue
                for (m in marks) {
                    val min = m.groupValues[1].toLongOrNull() ?: 0L
                    val sec = m.groupValues[2].toLongOrNull() ?: 0L
                    val frac = m.groupValues[3].let {
                        if (it.isEmpty()) 0L else it.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                    }
                    timed.add((min * 60_000 + sec * 1000 + frac) to text)
                }
            }
            timed.sortBy { it.first }
        }
        return timed to plain
    }

    private fun get(url: String): String? {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 12000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", "Motly Android (https://github.com/4nir/Motly)")
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            val text = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
            conn.disconnect()
            text
        } catch (e: Exception) {
            null
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

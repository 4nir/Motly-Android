package com.motly.scl

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class HttpError(val code: Int, msg: String) : IOException(msg)

object Net {
    const val API = "https://api-v2.soundcloud.com"
    const val WEB = "https://soundcloud.com"
    const val GW = "https://motlysuana.org"
    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private var prefs: SharedPreferences? = null

    @Volatile
    private var cid: String? = null

    fun init(ctx: Context) {
        prefs = ctx.applicationContext.getSharedPreferences("motly", Context.MODE_PRIVATE)
        cid = prefs?.getString("cid", null)
    }

    private fun open(url: String, method: String, headers: Map<String, String>): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 25000
        conn.requestMethod = method
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept-Language", "ar,en;q=0.8")
        for ((k, v) in headers) conn.setRequestProperty(k, v)
        return conn
    }

    private fun body(conn: HttpURLConnection): String {
        val code = conn.responseCode
        if (code < 200 || code > 299) {
            try {
                conn.errorStream?.close()
            } catch (ignored: Exception) {
            }
            throw HttpError(code, "HTTP $code")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun rawGet(url: String, accept: String, headers: Map<String, String> = emptyMap()): String {
        val conn = open(url, "GET", headers)
        try {
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Accept", accept)
            conn.setRequestProperty("Origin", WEB)
            conn.setRequestProperty("Referer", "$WEB/")
            return body(conn)
        } finally {
            conn.disconnect()
        }
    }

    /** Plain unauthenticated GET used by the sign-in handshake. */
    fun plainGet(url: String): String = rawGet(url, "application/json")

    private fun withCid(url: String, id: String): String {
        if (url.contains("client_id=")) return url
        val sep = if (url.contains("?")) "&" else "?"
        return url + sep + "client_id=" + id
    }

    private fun validate(candidate: String): Boolean {
        return try {
            rawGet("$API/search/tracks?q=a&limit=1&client_id=$candidate", "application/json")
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun accept(candidate: String): String {
        cid = candidate
        prefs?.edit()?.putString("cid", candidate)?.apply()
        return candidate
    }

    @Synchronized
    fun clientId(): String {
        cid?.let { return it }
        val html = rawGet("$WEB/", "text/html")
        val candidates = ArrayList<String>()
        Regex("\"hydratable\"\\s*:\\s*\"apiClient\"\\s*,\\s*\"data\"\\s*:\\s*\\{\\s*\"id\"\\s*:\\s*\"([A-Za-z0-9]+)\"")
            .find(html)?.let { candidates.add(it.groupValues[1]) }
        Regex("client_id[\"']?\\s*[:=]\\s*[\"']([A-Za-z0-9]{24,40})[\"']")
            .find(html)?.let { candidates.add(it.groupValues[1]) }
        Regex("[A-Za-z0-9]{32}").findAll(html).take(8).forEach { candidates.add(it.value) }
        for (c in candidates.distinct()) {
            if (validate(c)) return accept(c)
        }
        val bundles = Regex("src=\"(https://a-v2\\.sndcdn\\.com/assets/[^\"]+\\.js)\"")
            .findAll(html).take(6).map { it.groupValues[1] }.toList()
        for (b in bundles) {
            val js = try {
                rawGet(b, "application/javascript")
            } catch (e: Exception) {
                continue
            }
            val m = Regex("client_id\\s*[:=]\\s*[\"']([A-Za-z0-9]{24,40})[\"']").find(js)
            val c = m?.groupValues?.get(1) ?: continue
            if (validate(c)) return accept(c)
        }
        throw IOException("تعذر الاتصال بسون كلاود")
    }

    fun get(pathOrUrl: String): String {
        val url = if (pathOrUrl.startsWith("http")) pathOrUrl else API + pathOrUrl
        var id = clientId()
        try {
            return rawGet(withCid(url, id), "application/json")
        } catch (e: HttpError) {
            if (e.code == 401 || e.code == 403) {
                cid = null
                prefs?.edit()?.remove("cid")?.apply()
                id = clientId()
                return rawGet(withCid(url, id), "application/json")
            }
            throw e
        }
    }

    fun json(pathOrUrl: String): JSONObject = JSONObject(get(pathOrUrl))

    fun jsonArray(pathOrUrl: String): JSONArray = JSONArray(get(pathOrUrl))

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    // ---------- anonymous catalogue (public web client_id) ----------

    fun charts(genre: String, limit: Int): List<Track> {
        val j = json("/charts?kind=trending&genre=${enc(genre)}&limit=$limit")
        val arr = j.optJSONArray("collection") ?: return emptyList()
        val out = ArrayList<Track>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val t = item.optJSONObject("track") ?: continue
            Parse.track(t)?.let { out.add(it) }
        }
        return out
    }

    fun searchTracks(q: String, offset: Int): List<Track> {
        val j = json("/search/tracks?q=${enc(q)}&limit=30&offset=$offset&access=playable,preview,blocked")
        return Parse.tracks(j.optJSONArray("collection"))
    }

    fun searchPlaylists(q: String, offset: Int): List<Playlist> {
        val j = json("/search/playlists?q=${enc(q)}&limit=30&offset=$offset")
        return Parse.playlists(j.optJSONArray("collection"))
    }

    fun searchUsers(q: String, offset: Int): List<User> {
        val j = json("/search/users?q=${enc(q)}&limit=30&offset=$offset")
        return Parse.users(j.optJSONArray("collection"))
    }

    fun trackById(id: Long): Track? = Parse.track(json("/tracks/$id?access=playable,preview,blocked"))

    fun related(id: Long): List<Track> {
        val j = json("/tracks/$id/related?limit=30&access=playable,preview,blocked")
        return Parse.tracks(j.optJSONArray("collection"))
    }

    fun user(id: Long): User? = Parse.user(json("/users/$id"))

    fun userTracks(id: Long, offset: Int): List<Track> {
        val j = json("/users/$id/tracks?limit=30&offset=$offset&access=playable,preview,blocked")
        return Parse.tracks(j.optJSONArray("collection"))
    }

    fun userPlaylists(id: Long, offset: Int): List<Playlist> {
        val j = json("/users/$id/playlists?limit=30&offset=$offset")
        return Parse.playlists(j.optJSONArray("collection"))
    }

    fun playlist(id: Long): Playlist? {
        val j = json("/playlists/$id?representation=full&access=playable,preview,blocked")
        val p = Parse.playlist(j) ?: return null
        val missing = p.tracks.filter { it.streamUrl == null }.map { it.id }.take(120)
        if (missing.isEmpty()) return p
        val found = HashMap<Long, Track>()
        for (chunk in missing.chunked(40)) {
            try {
                val arr = jsonArray("/tracks?ids=${chunk.joinToString(",")}&access=playable,preview,blocked")
                for (t in Parse.tracks(arr)) found[t.id] = t
            } catch (ignored: Exception) {
            }
        }
        if (found.isEmpty()) return p
        return p.copy(tracks = p.tracks.map { found[it.id] ?: it })
    }

    fun streamUri(t: Track): String? {
        val base = t.streamUrl ?: return null
        val sb = StringBuilder(withCid(base, clientId()))
        t.trackAuth?.let { sb.append("&track_authorization=").append(it) }
        return sb.toString()
    }

    fun resolveStream(transcodingUrl: String): String {
        val headers = HashMap<String, String>()
        Auth.token()?.let { headers["Authorization"] = "OAuth $it" }
        val j = JSONObject(rawGet(transcodingUrl, "application/json", headers))
        val u = j.optString("url", "")
        if (u.isEmpty()) throw IOException("stream unavailable")
        return u
    }

    // ---------- signed-in gateway (x-session-id) ----------

    private fun gwHeaders(): Map<String, String> {
        val sid = Auth.session() ?: throw HttpError(401, "مش مسجل دخول")
        return mapOf("x-session-id" to sid, "Accept" to "application/json")
    }

    private fun apiAuthed(path: String): String {
        val tok = Auth.token() ?: throw HttpError(401, "مفيش توكن")
        val url = if (path.startsWith("http")) path else API + path
        val conn = open(withCid(url, clientId()), "GET", mapOf(
            "Authorization" to "OAuth $tok",
            "Accept" to "application/json",
            "Origin" to WEB,
            "Referer" to "$WEB/"))
        try {
            return body(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun apiAuthedMutate(method: String, path: String): Boolean {
        val tok = Auth.token() ?: return false
        val conn = open(withCid(API + path, clientId()), method, mapOf("Authorization" to "OAuth $tok"))
        try {
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            try {
                conn.inputStream?.close()
            } catch (ignored: Exception) {
            }
            if (code == 401) throw HttpError(401, "HTTP 401")
            return code in 200..299
        } finally {
            conn.disconnect()
        }
    }

    private fun authedTracks(path: String): List<Track> =
        Parse.tracks(JSONObject(apiAuthed(path)).optJSONArray("collection"))

    private fun authedPlaylists(path: String): List<Playlist> =
        Parse.playlists(JSONObject(apiAuthed(path)).optJSONArray("collection"))

    fun gwGet(path: String): String = rawGet(GW + path, "application/json", gwHeaders())

    fun gwJson(path: String): JSONObject = JSONObject(gwGet(path))

    fun gwMutate(method: String, path: String, session: String? = null): Boolean {
        val sid = session ?: Auth.session() ?: return false
        val conn = open(GW + path, method, mapOf("x-session-id" to sid))
        try {
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            try {
                conn.inputStream?.close()
            } catch (ignored: Exception) {
            }
            if (code == 401) throw HttpError(401, "HTTP 401")
            return code in 200..299
        } finally {
            conn.disconnect()
        }
    }

    private fun collection(j: JSONObject): JSONArray = j.optJSONArray("collection") ?: JSONArray()

    fun gwTracks(path: String): List<Track> = Parse.tracks(collection(gwJson(path)))

    fun gwPlaylists(path: String): List<Playlist> = Parse.playlists(collection(gwJson(path)))

    fun me(): User {
        val j = if (Auth.tokenMode()) JSONObject(apiAuthed("/me")) else gwJson("/me")
        return Parse.user(j) ?: throw IOException("بروفايل غير صالح")
    }

    fun likedTracks(page: Int): List<Track> = if (Auth.tokenMode())
        authedTracks("/me/likes/tracks?limit=50&offset=${page * 50}&linked_partitioning=1")
    else gwTracks("/me/likes/tracks?limit=50&page=$page")

    fun likedPlaylists(page: Int): List<Playlist> = if (Auth.tokenMode())
        authedPlaylists("/me/likes/playlists?limit=50&offset=${page * 50}&linked_partitioning=1")
    else gwPlaylists("/me/likes/playlists?limit=50&page=$page")

    fun myPlaylists(page: Int): List<Playlist> = if (Auth.tokenMode())
        authedPlaylists("/me/playlists?limit=50&offset=${page * 50}&linked_partitioning=1")
    else gwPlaylists("/me/playlists?limit=50&page=$page")

    fun feedTracks(page: Int): List<Track> = if (Auth.tokenMode())
        authedTracks("/me/feed/tracks?limit=30&offset=${page * 30}&linked_partitioning=1")
    else gwTracks("/me/feed/tracks?limit=30&page=$page")

    fun playHistory(): List<Track> = if (Auth.tokenMode())
        authedTracks("/me/play-history/tracks?limit=50&linked_partitioning=1")
    else gwTracks("/discover/play-history?limit=50")

    fun like(trackId: Long, on: Boolean) {
        if (Auth.tokenMode()) {
            apiAuthedMutate(if (on) "POST" else "DELETE", "/likes/tracks/$trackId")
        } else {
            gwMutate(if (on) "POST" else "DELETE", "/likes/tracks/soundcloud%3Atracks%3A$trackId")
        }
    }

    fun follow(userId: Long, on: Boolean) {
        if (Auth.tokenMode()) {
            apiAuthedMutate(if (on) "PUT" else "DELETE", "/me/followings/$userId")
        } else {
            gwMutate(if (on) "PUT" else "DELETE", "/me/followings/soundcloud%3Ausers%3A$userId")
        }
    }

    fun isFollowing(userId: Long): Boolean {
        val myId = Auth.me?.id ?: return false
        return try {
            if (Auth.tokenMode()) {
                apiAuthed("/users/$myId/followings/$userId").trim() == "true"
            } else {
                gwGet("/users/soundcloud%3Ausers%3A$myId/followings/soundcloud%3Ausers%3A$userId").trim() == "true"
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Resolves a full-length stream URL through the gateway (302 to SoundCloud's CDN). */
    fun resolveGatewayStream(trackId: Long, hq: Boolean = true): String? {
        val sid = Auth.session() ?: return null
        val suffix = if (hq) "?quality=hq" else ""
        val conn = open(GW + "/tracks/soundcloud%3Atracks%3A$trackId/stream" + suffix, "GET", mapOf("x-session-id" to sid))
        try {
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            try {
                conn.inputStream?.close()
            } catch (ignored: Exception) {
            }
            if (code == 401) throw HttpError(401, "HTTP 401")
            if (code == 301 || code == 302 || code == 303 || code == 307) {
                val loc = conn.getHeaderField("Location")
                return if (loc.isNullOrEmpty()) null else loc
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun qualityTarget(): Int = when (Settings.quality()) {
        1 -> 256
        2 -> 160
        3 -> 96
        else -> 0
    }

    /** Picks a transcoding whose bitrate is closest to the requested quality. */
    fun pickTranscoding(j: JSONObject, target: Int): Pair<String, String>? {
        val media = j.optJSONObject("media") ?: return null
        val arr = media.optJSONArray("transcodings") ?: return null
        var bestScore = Int.MIN_VALUE
        var bestUrl: String? = null
        var bestKind = "hls"
        val want = if (target > 0) target else 160
        for (i in 0 until arr.length()) {
            val tr = arr.optJSONObject(i) ?: continue
            val url = tr.optString("url", "")
            if (url.isEmpty()) continue
            val preset = tr.optString("preset", "")
            if (preset.contains("preview")) continue
            val proto = tr.optJSONObject("format")?.optString("protocol", "") ?: ""
            val kbps = Regex("(\\d{2,3})").find(preset)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            var score = -Math.abs(kbps - want)
            if (kbps == 0) score -= 40
            if (proto == "hls") score += 2
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
                bestKind = if (proto == "hls") "hls" else "progressive"
            }
        }
        val u = bestUrl ?: return null
        return u to bestKind
    }

    /**
     * Best playable stream for a track: the signed-in gateway stream first (full length, HQ when the
     * account allows it), then the public transcoding path for anonymous playback or 30s previews.
     */
    fun playableStream(t: Track): Pair<String, Boolean>? {
        if (Auth.tokenMode()) {
            val url = streamUri(t) ?: return null
            val direct = try {
                resolveStream(url)
            } catch (e: Exception) {
                null
            }
            if (direct != null) return direct to (t.streamKind == "hls" || direct.contains(".m3u8"))
            val fresh = try {
                Parse.track(JSONObject(apiAuthed("/tracks/${t.id}?access=playable,preview,blocked")))
            } catch (e: Exception) {
                null
            } ?: return null
            val u2 = streamUri(fresh) ?: return null
            val r2 = try {
                resolveStream(u2)
            } catch (e: Exception) {
                null
            } ?: return null
            return r2 to (fresh.streamKind == "hls" || r2.contains(".m3u8"))
        }
        val target = qualityTarget()
        if (Auth.isSignedIn()) {
            val direct = try {
                resolveGatewayStream(t.id, Settings.quality() != 3)
            } catch (e: Exception) {
                null
            }
            if (!direct.isNullOrEmpty()) return direct to direct.contains(".m3u8")
        }
        if (target > 0) {
            val picked = try {
                pickTranscoding(json("/tracks/${t.id}?access=playable,preview,blocked"), target)
            } catch (e: Exception) {
                null
            }
            if (picked != null) {
                val auth = t.trackAuth
                val sb = StringBuilder(withCid(picked.first, clientId()))
                if (auth != null) sb.append("&track_authorization=").append(auth)
                val resolved = try {
                    resolveStream(sb.toString())
                } catch (e: Exception) {
                    null
                }
                if (resolved != null) {
                    return resolved to (picked.second == "hls" || resolved.contains(".m3u8"))
                }
            }
        }
        val url = streamUri(t) ?: return null
        val resolved = try {
            resolveStream(url)
        } catch (e: Exception) {
            null
        } ?: return null
        return resolved to (t.streamKind == "hls" || resolved.contains(".m3u8"))
    }
}

fun latestRelease(): String? {
    return try {
        val conn = java.net.URL("https://api.github.com/repos/4nir/Motly/releases/latest").openConnection() as HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 12000
        conn.setRequestProperty("User-Agent", "Motly-Android")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        val code = conn.responseCode
        val text = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
        conn.disconnect()
        if (text == null) null else JSONObject(text).optString("tag_name", "")
    } catch (e: Exception) {
        null
    }
}

object Likes {
    private val ids = HashSet<Long>()

    @Synchronized
    fun contains(id: Long): Boolean = ids.contains(id)

    @Synchronized
    fun mark(id: Long, liked: Boolean) {
        if (liked) ids.add(id) else ids.remove(id)
    }

    @Synchronized
    fun replaceAll(list: List<Track>) {
        ids.clear()
        for (t in list) ids.add(t.id)
    }

    /** Loads the first pages of the signed-in user's likes so the like button reflects the account. */
    fun load() {
        if (!Auth.isSignedIn()) {
            replaceAll(emptyList())
            return
        }
        val all = ArrayList<Track>()
        for (page in 0..3) {
            val chunk = try {
                Net.likedTracks(page)
            } catch (e: Exception) {
                break
            }
            if (chunk.isEmpty()) break
            all.addAll(chunk)
            if (chunk.size < 50) break
        }
        if (all.isNotEmpty()) replaceAll(all)
    }
}

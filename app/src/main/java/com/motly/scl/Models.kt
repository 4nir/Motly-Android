package com.motly.scl

import org.json.JSONArray
import org.json.JSONObject

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val artwork: String?,
    val durationMs: Long,
    val streamUrl: String?,
    val streamKind: String?,
    val trackAuth: String?,
    val permalink: String?,
    val plays: Long,
    val userId: Long = 0L,
    val userAvatar: String? = null,
    val liked: Boolean = false,
    val preview: Boolean = false,
    val genre: String? = null
) {
    val playable: Boolean get() = streamUrl != null || Auth.isSignedIn()
}

data class Playlist(
    val id: Long,
    val title: String,
    val artwork: String?,
    val count: Int,
    val artist: String,
    val tracks: List<Track> = emptyList(),
    val userId: Long = 0L,
    val permalink: String? = null
)

data class User(
    val id: Long,
    val username: String,
    val avatar: String?,
    val permalink: String?,
    val followers: Long = 0L,
    val trackCount: Long = 0L,
    val verified: Boolean = false,
    val city: String = "",
    val plan: String? = null,
    val isGoPlus: Boolean = false,
    val isFollowing: Boolean = false
)

object Parse {

    private fun str(o: JSONObject, key: String, def: String): String {
        val v = o.optString(key, "")
        return if (v.isEmpty() || v == "null") def else v
    }

    private fun artOf(o: JSONObject): String? {
        val a = o.optString("artwork_url", "")
        if (a.isNotEmpty() && a != "null") return a.replace("-large", "-t500x500")
        val u = o.optJSONObject("user")?.optString("avatar_url", "") ?: ""
        if (u.isNotEmpty() && u != "null") return u.replace("-large", "-t500x500")
        return null
    }

    class Stream(val url: String, val kind: String, val auth: String?, val preview: Boolean)

    fun stream(t: JSONObject): Stream? {
        val media = t.optJSONObject("media") ?: return null
        val arr = media.optJSONArray("transcodings") ?: return null
        var hlsSq: Stream? = null
        var hlsAny: Stream? = null
        var prog: Stream? = null
        var preview: Stream? = null
        val auth = t.optString("track_authorization", "").let { if (it.isEmpty()) null else it }
        for (i in 0 until arr.length()) {
            val tr = arr.optJSONObject(i) ?: continue
            val url = tr.optString("url", "")
            if (url.isEmpty()) continue
            val proto = tr.optJSONObject("format")?.optString("protocol", "") ?: ""
            val preset = tr.optString("preset", "")
            val isPreview = preset.contains("preview") || tr.optBoolean("is_legacy_transcoding", false) && preset.contains("0_1")
            if (isPreview) {
                if (preview == null) preview = Stream(url, proto, auth, true)
                continue
            }
            if (proto == "hls") {
                if ((preset == "abr_sq" || preset == "aac_160k") && hlsSq == null) hlsSq = Stream(url, "hls", auth, false)
                if (hlsAny == null) hlsAny = Stream(url, "hls", auth, false)
            } else if (proto == "progressive" && prog == null) {
                prog = Stream(url, "progressive", auth, false)
            }
        }
        return hlsSq ?: hlsAny ?: prog ?: preview
    }

    fun track(t: JSONObject): Track? {
        if (t.optString("kind", "") == "playlist") return null
        val id = t.optLong("id", 0L)
        if (id == 0L) return null
        val st = stream(t)
        val full = t.optLong("full_duration", 0L)
        val dur = if (full > 0) full else t.optLong("duration", 0L)
        val u = t.optJSONObject("user")
        val avatar = u?.optString("avatar_url", "")?.let { if (it.isEmpty() || it == "null") null else it.replace("-large", "-t500x500") }
        return Track(
            id = id,
            title = str(t, "title", "بدون عنوان"),
            artist = u?.let { str(it, "username", "") } ?: "",
            artwork = artOf(t),
            durationMs = dur,
            streamUrl = st?.url,
            streamKind = st?.kind,
            trackAuth = st?.auth,
            permalink = str(t, "permalink_url", ""),
            plays = t.optLong("playback_count", 0L),
            userId = u?.optLong("id", 0L) ?: 0L,
            userAvatar = avatar,
            liked = t.optBoolean("user_favorite", false),
            preview = st?.preview == true,
            genre = str(t, "genre", "")
        )
    }

    fun tracks(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        val out = ArrayList<Track>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            track(o)?.let { out.add(it) }
        }
        return out
    }

    fun playlist(p: JSONObject): Playlist? {
        val id = p.optLong("id", 0L)
        if (id == 0L) return null
        val u = p.optJSONObject("user")
        return Playlist(
            id = id,
            title = str(p, "title", "قائمة"),
            artwork = artOf(p),
            count = p.optInt("track_count", 0),
            artist = u?.let { str(it, "username", "") } ?: "",
            tracks = tracks(p.optJSONArray("tracks")),
            userId = u?.optLong("id", 0L) ?: 0L,
            permalink = str(p, "permalink_url", "")
        )
    }

    fun playlists(arr: JSONArray?): List<Playlist> {
        if (arr == null) return emptyList()
        val out = ArrayList<Playlist>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            playlist(o)?.let { out.add(it) }
        }
        return out
    }

    fun user(o: JSONObject?): User? {
        if (o == null) return null
        val id = o.optLong("id", 0L)
        if (id == 0L) return null
        var plan: String? = o.optString("plan", "").let { if (it.isEmpty() || it == "null") null else it }
        var goPlus = plan?.let { p ->
            val l = p.lowercase()
            l.contains("go+") || l.contains("pro") || l.contains("high") || l.contains("next")
        } ?: false
        val prod = o.optJSONObject("consumer_subscription")?.optJSONObject("product")
        if (prod != null) {
            val pid = prod.optString("id", "").lowercase()
            val pname = prod.optString("name", "")
            if (pid.contains("high-tier") || pid.contains("mid-tier") || pid.contains("go")) goPlus = true
            if (pname.isNotEmpty()) plan = pname
        }
        return User(
            id = id,
            username = str(o, "username", "فنان"),
            avatar = o.optString("avatar_url", "").let { if (it.isEmpty() || it == "null") null else it.replace("-large", "-t500x500") },
            permalink = str(o, "permalink_url", ""),
            followers = o.optLong("followers_count", 0L),
            trackCount = o.optLong("track_count", 0L),
            verified = o.optBoolean("verified", false),
            city = str(o, "city", ""),
            plan = plan,
            isGoPlus = goPlus,
            isFollowing = o.optBoolean("user_follow", false)
        )
    }

    fun users(arr: JSONArray?): List<User> {
        if (arr == null) return emptyList()
        val out = ArrayList<User>(arr.length())
        for (i in 0 until arr.length()) {
            user(arr.optJSONObject(i))?.let { out.add(it) }
        }
        return out
    }
}

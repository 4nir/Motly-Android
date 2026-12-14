package com.motly.scl

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.Equalizer
import org.json.JSONArray
import org.json.JSONObject

/** Local settings that are not tied to the SoundCloud account. */
object Settings {
    private var prefs: SharedPreferences? = null

    fun init(c: Context) {
        prefs = c.applicationContext.getSharedPreferences("motly_settings", Context.MODE_PRIVATE)
    }

    fun theme(): Int = prefs?.getInt("theme", 0) ?: 0
    fun setTheme(v: Int) {
        prefs?.edit()?.putInt("theme", v)?.apply()
    }

    fun cacheMb(): Int = prefs?.getInt("cache_mb", 200) ?: 200
    fun setCacheMb(v: Int) {
        prefs?.edit()?.putInt("cache_mb", v)?.apply()
    }

    fun clearCachePending(): Boolean = prefs?.getBoolean("cache_clear", false) ?: false
    fun setClearCachePending(v: Boolean) {
        prefs?.edit()?.putBoolean("cache_clear", v)?.apply()
    }

    fun fadeSec(): Int = prefs?.getInt("fade_sec", 0) ?: 0
    fun setFadeSec(v: Int) {
        prefs?.edit()?.putInt("fade_sec", v)?.apply()
    }

    fun pitch(): Int = prefs?.getInt("pitch", 0) ?: 0
    fun setPitch(v: Int) {
        prefs?.edit()?.putInt("pitch", v)?.apply()
    }

    fun eqEnabled(): Boolean = prefs?.getBoolean("eq_on", false) ?: false
    fun setEqEnabled(v: Boolean) {
        prefs?.edit()?.putBoolean("eq_on", v)?.apply()
    }

    fun eqLevels(): IntArray {
        val raw = prefs?.getString("eq_levels", null) ?: return IntArray(0)
        return try {
            val arr = JSONArray(raw)
            IntArray(arr.length()) { arr.optInt(it, 0) }
        } catch (e: Exception) {
            IntArray(0)
        }
    }

    fun setEqLevels(levels: IntArray) {
        val arr = JSONArray()
        for (v in levels) arr.put(v)
        prefs?.edit()?.putString("eq_levels", arr.toString())?.apply()
    }

    fun customPresets(): LinkedHashMap<String, IntArray> {
        val out = LinkedHashMap<String, IntArray>()
        val raw = prefs?.getString("eq_presets", null) ?: return out
        try {
            val o = JSONObject(raw)
            for (k in o.keys()) {
                val arr = o.optJSONArray(k) ?: continue
                out[k] = IntArray(arr.length()) { arr.optInt(it, 0) }
            }
        } catch (ignored: Exception) {
        }
        return out
    }

    fun savePreset(name: String, levels: IntArray) {
        val o = JSONObject()
        for ((k, v) in customPresets()) {
            val arr = JSONArray()
            for (x in v) arr.put(x)
            o.put(k, arr)
        }
        val arr = JSONArray()
        for (x in levels) arr.put(x)
        o.put(name, arr)
        prefs?.edit()?.putString("eq_presets", o.toString())?.apply()
    }

    fun deletePreset(name: String) {
        val o = JSONObject()
        for ((k, v) in customPresets()) {
            if (k == name) continue
            val arr = JSONArray()
            for (x in v) arr.put(x)
            o.put(k, arr)
        }
        prefs?.edit()?.putString("eq_presets", o.toString())?.apply()
    }

    fun quality(): Int = prefs?.getInt("quality", 0) ?: 0
    fun setQuality(v: Int) {
        prefs?.edit()?.putInt("quality", v)?.apply()
    }

    fun normalize(): Boolean = prefs?.getBoolean("normalize", false) ?: false
    fun setNormalize(v: Boolean) {
        prefs?.edit()?.putBoolean("normalize", v)?.apply()
    }

    fun noArtwork(): Boolean = prefs?.getBoolean("no_art", false) ?: false
    fun setNoArtwork(v: Boolean) {
        prefs?.edit()?.putBoolean("no_art", v)?.apply()
    }

    fun lightArtwork(): Boolean = prefs?.getBoolean("light_art", false) ?: false
    fun setLightArtwork(v: Boolean) {
        prefs?.edit()?.putBoolean("light_art", v)?.apply()
    }
}

/** Device equalizer bound to the playback audio session. */
object Eq {
    private var effect: Equalizer? = null
    var bands = 0
        private set
    var minLevel = -1500
        private set
    var maxLevel = 1500
        private set
    private var lastSession = 0

    fun attach(sessionId: Int) {
        if (sessionId == 0) return
        release()
        lastSession = sessionId
        effect = try {
            Equalizer(0, sessionId)
        } catch (e: Exception) {
            null
        }
        val eq = effect ?: return
        bands = eq.numberOfBands.toInt()
        val range = eq.bandLevelRange
        minLevel = range[0].toInt()
        maxLevel = range[1].toInt()
        applyStored()
    }

    fun available(): Boolean = effect != null

    fun bandFreq(i: Int): Int {
        val eq = effect ?: return 0
        return try {
            eq.getCenterFreq(i.toShort()) / 1000
        } catch (e: Exception) {
            0
        }
    }

    fun devicePresetNames(): List<String> {
        val eq = effect ?: return emptyList()
        val out = ArrayList<String>()
        try {
            for (i in 0 until eq.numberOfPresets.toInt()) {
                out.add(eq.getPresetName(i.toShort()))
            }
        } catch (ignored: Exception) {
        }
        return out
    }

    fun applyDevicePreset(index: Int) {
        val eq = effect ?: return
        try {
            eq.usePreset(index.toShort())
            val levels = IntArray(bands)
            for (i in 0 until bands) levels[i] = eq.getBandLevel(i.toShort()).toInt()
            Settings.setEqLevels(levels)
            Settings.setEqEnabled(true)
            eq.enabled = true
        } catch (ignored: Exception) {
        }
    }

    fun applyStored() {
        val eq = effect ?: return
        try {
            val stored = Settings.eqLevels()
            if (stored.size == bands) {
                for (i in 0 until bands) eq.setBandLevel(i.toShort(), stored[i].toShort())
            }
            eq.enabled = Settings.eqEnabled()
        } catch (ignored: Exception) {
        }
    }

    fun setBand(index: Int, levelMb: Int) {
        val eq = effect ?: return
        try {
            eq.setBandLevel(index.toShort(), levelMb.toShort())
        } catch (ignored: Exception) {
        }
        val levels = currentLevels()
        if (index in levels.indices) levels[index] = levelMb
        Settings.setEqLevels(levels)
        Settings.setEqEnabled(true)
        try {
            eq.enabled = true
        } catch (ignored: Exception) {
        }
    }

    fun currentLevels(): IntArray {
        val eq = effect ?: return Settings.eqLevels()
        val out = IntArray(bands)
        for (i in 0 until bands) {
            out[i] = try {
                eq.getBandLevel(i.toShort()).toInt()
            } catch (e: Exception) {
                0
            }
        }
        return out
    }

    fun setEnabled(on: Boolean) {
        Settings.setEqEnabled(on)
        try {
            effect?.enabled = on
        } catch (ignored: Exception) {
        }
    }

    fun release() {
        try {
            effect?.release()
        } catch (ignored: Exception) {
        }
        effect = null
        bands = 0
    }
}

data class Segment(val a: Long, val b: Long)

/** A-B section bookmarks saved per track, like the desktop client's bookmarks.json. */
object Bookmarks {
    private var prefs: SharedPreferences? = null

    fun init(c: Context) {
        prefs = c.applicationContext.getSharedPreferences("motly_bookmarks", Context.MODE_PRIVATE)
    }

    fun all(trackId: Long): List<Segment> {
        val raw = prefs?.getString(trackId.toString(), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Segment>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(Segment(o.optLong("a", 0L), o.optLong("b", 0L)))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(trackId: Long, a: Long, b: Long) {
        val list = all(trackId).toMutableList()
        list.add(Segment(a, b))
        save(trackId, list)
    }

    fun remove(trackId: Long, index: Int) {
        val list = all(trackId).toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            save(trackId, list)
        }
    }

    private fun save(trackId: Long, list: List<Segment>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(JSONObject().put("a", s.a).put("b", s.b))
        }
        prefs?.edit()?.putString(trackId.toString(), arr.toString())?.apply()
    }
}

/** Active A-B loop over the playing track. */
object AbLoop {
    var a: Long = -1
    var b: Long = -1

    val active: Boolean get() = a >= 0 && b > a

    fun markA(pos: Long) {
        a = pos
        if (b <= a) b = -1
    }

    fun markB(pos: Long) {
        if (pos > a) b = pos
    }

    fun play(seg: Segment) {
        a = seg.a
        b = seg.b
    }

    fun clear() {
        a = -1
        b = -1
    }
}

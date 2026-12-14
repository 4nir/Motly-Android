package com.motly.scl

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Store {
    private var prefs: SharedPreferences? = null

    fun init(c: Context) {
        prefs = c.applicationContext.getSharedPreferences("motly_store", Context.MODE_PRIVATE)
    }

    fun history(): List<JSONObject> {
        val raw = prefs?.getString("history", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<JSONObject>()
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addHistory(t: Track) {
        val list = ArrayList<JSONObject>()
        list.add(JSONObject().apply {
            put("id", t.id)
            put("title", t.title)
            put("artist", t.artist)
            put("art", t.artwork ?: "")
            put("dur", t.durationMs)
        })
        for (o in history()) {
            if (o.optLong("id") != t.id && list.size < 60) list.add(o)
        }
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs?.edit()?.putString("history", arr.toString())?.apply()
    }

    fun clearHistory() {
        prefs?.edit()?.remove("history")?.apply()
    }

    fun pref(key: String, def: Boolean): Boolean = prefs?.getBoolean(key, def) ?: def

    fun setPref(key: String, v: Boolean) {
        prefs?.edit()?.putBoolean(key, v)?.apply()
    }
}

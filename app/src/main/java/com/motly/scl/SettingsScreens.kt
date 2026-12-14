package com.motly.scl

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

fun settingsRow(act: MainActivity, title: String, sub: String, onClick: () -> Unit): LinearLayout {
    val row = LinearLayout(act)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.CENTER_VERTICAL
    row.setPadding(act.dp(16), act.dp(13), act.dp(16), act.dp(13))
    row.isClickable = true
    val attrs = intArrayOf(android.R.attr.selectableItemBackground)
    val ta = act.obtainStyledAttributes(attrs)
    row.background = ta.getDrawable(0)
    ta.recycle()
    val col = LinearLayout(act)
    col.orientation = LinearLayout.VERTICAL
    col.addView(label(act, title, 14.5f, Theme.TEXT))
    if (sub.isNotEmpty()) {
        val s = label(act, sub, 12f, Theme.DIM)
        s.maxLines = 2
        col.addView(s)
    }
    row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    val chev = label(act, "‹", 18f, Theme.DIM)
    row.addView(chev)
    row.setOnClickListener { onClick() }
    return row
}

fun switchRow(act: MainActivity, title: String, on: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
    val row = LinearLayout(act)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.CENTER_VERTICAL
    row.setPadding(act.dp(16), act.dp(13), act.dp(16), act.dp(13))
    row.isClickable = true
    row.addView(label(act, title, 14.5f, Theme.TEXT),
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    val pill = TextView(act)
    pill.text = if (on) "شغال" else "مقفول"
    pill.setTextColor(if (on) Theme.BG else Theme.DIM)
    pill.textSize = 12f
    pill.setPadding(act.dp(12), act.dp(5), act.dp(12), act.dp(5))
    pill.background = rounded(if (on) Theme.ACCENT else Theme.SURFACE2, 14, act)
    row.addView(pill)
    row.setOnClickListener { onToggle(!on) }
    return row
}

class ThemeScreen(private val act: MainActivity) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "المظهر") { act.back() })
        val current = Settings.theme()
        for ((i, p) in Theme.palettes.withIndex()) {
            val row = settingsRow(act, p.name, if (i == current) "مختار" else "", {
                Settings.setTheme(i)
                Theme.apply(i)
                act.recreate()
            })
            view.addView(row)
        }
    }
}

class EqScreen(private val act: MainActivity) {
    val view = LinearLayout(act)
    private val sliderBox = LinearLayout(act)
    private val status = label(act, "", 12f, Theme.DIM)
    private val handler = Handler(Looper.getMainLooper())
    private var built = false

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "مكافئ الصوت") { act.back() })
        status.setPadding(act.dp(16), act.dp(4), act.dp(16), act.dp(8))
        status.maxLines = 3
        view.addView(status)
        view.addView(switchRow(act, "تشغيل المكافئ", Settings.eqEnabled()) { on ->
            Eq.setEnabled(on)
            act.toast(if (on) "المكافئ شغال" else "المكافئ مقفول")
            build()
        })
        view.addView(sliderBox)
        build()
        view.addView(settingsRow(act, "احفظ الإعداد كـ preset", "بيتخزن على الجهاز", {
            val levels = currentLevels()
            if (levels.isEmpty()) {
                act.toast("شغّل مقطع الأول عشان تظبط المكافئ")
            } else {
                showSheet(act, "اسم الـ preset", listOf("مخصص ١" to { save("مخصص ١", levels) }, "مخصص ٢" to { save("مخصص ٢", levels) }))
            }
        }))
        view.addView(settingsRow(act, "امسح الـ presets المحفوظة", "", {
            for (k in Settings.customPresets().keys.toList()) Settings.deletePreset(k)
            act.toast("اتمسحت")
        }))
    }

    private fun save(name: String, levels: IntArray) {
        Settings.savePreset(name, levels)
        act.toast("اتحفظ: $name")
    }

    private fun currentLevels(): IntArray {
        val live = Eq.currentLevels()
        return if (live.isNotEmpty()) live else Settings.eqLevels()
    }

    private fun build() {
        sliderBox.removeAllViews()
        val bands = if (Eq.available()) Eq.bands else Settings.eqLevels().size
        if (bands == 0) {
            status.text = "المكافئ بيشتغل لما تبدأ تشغيل مقطع. شغّل أي حاجة وارجع هنا."
            return
        }
        status.text = if (Eq.available()) "المكافئ متوصل بالمشغل" else "بيتحفظ ويتطبق أول ما التشغيل يبدأ"
        val levels = currentLevels()
        val minL = if (Eq.available()) Eq.minLevel else -1500
        val maxL = if (Eq.available()) Eq.maxLevel else 1500
        for (i in 0 until bands) {
            val box = LinearLayout(act)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(act.dp(16), act.dp(4), act.dp(16), act.dp(4))
            val freq = if (Eq.available()) Eq.bandFreq(i) else 0
            val head = LinearLayout(act)
            head.orientation = LinearLayout.HORIZONTAL
            head.addView(label(act, if (freq >= 1000) "${freq / 1000} كHz" else "$freq Hz", 12.5f, Theme.DIM),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val valLabel = label(act, "${(levels.getOrElse(i) { 0 }) / 100} dB", 12.5f, Theme.DIM)
            head.addView(valLabel)
            box.addView(head)
            val bar = SeekBar(act)
            bar.max = maxL - minL
            bar.progress = (levels.getOrElse(i) { 0 } - minL).coerceIn(0, maxL - minL)
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val level = p + minL
                    valLabel.text = "${level / 100} dB"
                    if (Eq.available()) {
                        Eq.setBand(i, level)
                    } else {
                        val stored = Settings.eqLevels().copyOf(maxOf(Settings.eqLevels().size, bands))
                        val arr = IntArray(bands)
                        for (k in 0 until bands) arr[k] = stored.getOrElse(k) { 0 }
                        arr[i] = level
                        Settings.setEqLevels(arr)
                        Settings.setEqEnabled(true)
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            box.addView(bar)
            sliderBox.addView(box)
        }

        // presets
        val presetRow = LinearLayout(act)
        presetRow.orientation = LinearLayout.HORIZONTAL
        presetRow.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(6))
        val presets = ArrayList<Pair<String, IntArray>>()
        presets.addAll(builtinPresets(bands, minL, maxL))
        for ((k, v) in Settings.customPresets()) presets.add(k to v)
        val scroller = android.widget.HorizontalScrollView(act)
        scroller.isHorizontalScrollBarEnabled = false
        val chips = LinearLayout(act)
        chips.orientation = LinearLayout.HORIZONTAL
        scroller.addView(chips)
        for ((name, levelsArr) in presets) {
            val chip = pill(act, name, false)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.rightMargin = act.dp(8)
            chips.addView(chip, lp)
            chip.setOnClickListener {
                applyLevels(levelsArr, minL)
                build()
            }
        }
        presetRow.addView(scroller, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        sliderBox.addView(presetRow)
        built = true
    }

    private fun applyLevels(levels: IntArray, minL: Int) {
        if (Eq.available()) {
            for (i in 0 until Eq.bands) {
                Eq.setBand(i, levels.getOrElse(i) { 0 })
            }
        } else {
            Settings.setEqLevels(levels)
            Settings.setEqEnabled(true)
        }
        act.toast("اتطبق")
    }

    private fun builtinPresets(bands: Int, minL: Int, maxL: Int): List<Pair<String, IntArray>> {
        fun shape(f: (Float) -> Float): IntArray {
            val out = IntArray(bands)
            for (i in 0 until bands) {
                val x = if (bands == 1) 0f else i.toFloat() / (bands - 1).toFloat()
                out[i] = f(x).toInt().coerceIn(minL, maxL)
            }
            return out
        }
        return listOf(
            "مسطح" to shape { 0f },
            "بيس" to shape { x -> 900f * (1f - x) - 200f },
            "صوت" to shape { x -> 600f * (1f - Math.abs(x - 0.45f) * 2.2f) },
            "روك" to shape { x -> if (x < 0.25f || x > 0.75f) 700f else -300f },
            "إلكتروني" to shape { x -> if (x < 0.2f) 800f else if (x > 0.8f) 600f else -100f }
        )
    }
}

class CacheScreen(private val act: MainActivity) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "كاش الصوت") { act.back() })
        view.addView(settingsRow(act, "الحجم الحالي", "${Settings.cacheMb()} ميجا", {
            val opts = listOf(50, 100, 200, 500, 1024, 2048)
            showChoice(act, "حجم الكاش (ميجا)", opts.map { it.toString() }) { i ->
                Settings.setCacheMb(opts[i])
                act.toast("هيتطبق بعد إعادة تشغيل التطبيق")
                act.back()
            }
        }))
        view.addView(settingsRow(act, "امسح الكاش", "هيتطبق بعد إعادة التشغيل", {
            Settings.setClearCachePending(true)
            act.toast("الكاش هيتشال مع إعادة التشغيل")
        }))
        val note = label(act, "الكاش بيحفظ الصوت اللي سمعته على الجهاز عشان يشتغل أسرع ويوفر بيانات.", 12.5f, Theme.DIM)
        note.maxLines = 4
        note.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(10))
        view.addView(note)
    }
}

class BookmarksScreen(private val act: MainActivity) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "الفواصل المحفوظة") { act.back() })
        val body = ListBody(act)
        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val t = act.currentTrack()
        if (t == null) {
            body.show(emptyList(), "مفيش مقطع شغال")
        } else {
            val rows = ArrayList<Row>()
            rows.add(Row("احفظ المقطع الحالي كفاصل", "من A لـ B اللي محددين", null, "", round = true) {
                if (!AbLoop.active) {
                    act.toast("حدد A و B الأول")
                } else {
                    Bookmarks.add(t.id, AbLoop.a, AbLoop.b)
                    act.toast("اتحفظ الفاصل")
                    act.back()
                }
            })
            val saved = Bookmarks.all(t.id)
            for ((i, s2) in saved.withIndex()) {
                rows.add(Row(
                    fmtTime(s2.a) + " - " + fmtTime(s2.b), t.title, t.artwork, "شغّل", onLongClick = {
                        Bookmarks.remove(t.id, i)
                        act.toast("اتشال الفاصل")
                        act.back()
                    }
                ) {
                    AbLoop.play(s2)
                    act.controller?.seekTo(s2.a)
                    act.controller?.play()
                    act.back()
                })
            }
            body.show(rows, "مفيش فواصل محفوظة")
        }
    }
}

class UltraLiteScreen(private val act: MainActivity) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "الوضع الخفيف") { act.back() })
        view.addView(switchRow(act, "من غير صور الأغلفة", Settings.noArtwork()) { on ->
            Settings.setNoArtwork(on)
            act.toast("هيتطبق لما تفتح التطبيق تاني")
        })
        view.addView(switchRow(act, "صور بجودة أقل", Settings.lightArtwork()) { on ->
            Settings.setLightArtwork(on)
            act.toast("هيتطبق على الصور الجديدة")
        })
        val note = label(act, "الوضع الخفيف بيقلل استهلاك البيانات والذاكرة على حساب الصور.", 12.5f, Theme.DIM)
        note.maxLines = 3
        note.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(10))
        view.addView(note)
    }
}

class PlayHistoryScreen(private val act: MainActivity) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "سجل ساوند كلاود") { act.back() })
        val loaded = ArrayList<Track>()
        val body = PagedList(act, "مفيش سجل") { page ->
            if (page > 0) emptyList()
            else {
                val tracks = Net.playHistory()
                loaded.addAll(tracks)
                tracks.map { t -> trackRow(act, t) { act.playQueue(loaded, t.id) } }
            }
        }
        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        body.start()
    }
}

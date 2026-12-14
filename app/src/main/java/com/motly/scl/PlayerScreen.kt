package com.motly.scl

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.media3.common.Player

class PlayerScreen(private val act: MainActivity) {
    val view = LinearLayout(act)
    private val art = ImageView(act)
    private val title = TextView(act)
    private val artist = TextView(act)
    private val seek = SeekBar(act)
    private val posText = TextView(act)
    private val durText = TextView(act)
    private val playBtn = ImageView(act)
    private val shuffleBtn = ImageView(act)
    private val repeatBtn = ImageView(act)
    private val likeBtn = ImageView(act)
    private val speedLabel = TextView(act)
    private lateinit var abPill: TextView
    private lateinit var emptyHint: TextView
    private lateinit var pitchPill: TextView
    private var dragging = false
    private var lastArt: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 400)
        }
    }
    private val onChange: () -> Unit = { update() }

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.setPadding(act.dp(20), act.dp(10), act.dp(20), act.dp(12))

        val top = LinearLayout(act)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val close = icon(act, R.drawable.ic_close, Theme.TEXT, 22)
        close.setOnClickListener { act.back() }
        top.addView(close, LinearLayout.LayoutParams(act.dp(40), act.dp(40)))
        val nowLabel = TextView(act)
        nowLabel.text = "بيتشغل الآن"
        nowLabel.setTextColor(Theme.DIM)
        nowLabel.textSize = 12f
        nowLabel.gravity = Gravity.CENTER
        top.addView(nowLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val settingsIcon = icon(act, R.drawable.ic_settings, Theme.TEXT, 21)
        settingsIcon.setOnClickListener { act.push(SettingsScreen(act).view) }
        top.addView(settingsIcon, LinearLayout.LayoutParams(act.dp(40), act.dp(40)))
        val queue = icon(act, R.drawable.ic_queue, Theme.TEXT, 22)
        queue.setOnClickListener { act.push(QueueScreen(act).view) }
        top.addView(queue, LinearLayout.LayoutParams(act.dp(40), act.dp(40)))
        view.addView(top)

        art.scaleType = ImageView.ScaleType.FIT_CENTER
        view.addView(art, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        title.setTextColor(Theme.TEXT)
        title.textSize = 19f
        title.setTypeface(title.typeface, Typeface.BOLD)
        title.maxLines = 2
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        title.gravity = Gravity.CENTER
        title.text = "مفيش حاجة بتشتغل"
        val tp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        tp.topMargin = act.dp(12)
        view.addView(title, tp)

        artist.setTextColor(Theme.DIM)
        artist.textSize = 14f
        artist.gravity = Gravity.CENTER
        artist.maxLines = 1
        artist.isClickable = true
        artist.setOnClickListener {
            val t = act.currentTrack() ?: return@setOnClickListener
            if (t.userId > 0) act.openUser(t.userId, t.artist)
        }
        val ap = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        ap.topMargin = act.dp(4)
        view.addView(artist, ap)

        val seekRow = LinearLayout(act)
        seekRow.orientation = LinearLayout.HORIZONTAL
        seekRow.gravity = Gravity.CENTER_VERTICAL
        val srp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        srp.topMargin = act.dp(14)
        posText.setTextColor(Theme.DIM)
        posText.textSize = 11f
        posText.text = "0:00"
        durText.setTextColor(Theme.DIM)
        durText.textSize = 11f
        durText.text = "0:00"
        seekRow.addView(posText, LinearLayout.LayoutParams(act.dp(38), LinearLayout.LayoutParams.WRAP_CONTENT))
        seekRow.addView(seek, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        seekRow.addView(durText, LinearLayout.LayoutParams(act.dp(38), LinearLayout.LayoutParams.WRAP_CONTENT))
        durText.gravity = Gravity.END
        view.addView(seekRow, srp)

        val controls = LinearLayout(act)
        controls.orientation = LinearLayout.HORIZONTAL
        controls.gravity = Gravity.CENTER
        val cp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        cp.topMargin = act.dp(10)
        shuffleBtn.setImageResource(R.drawable.ic_shuffle)
        shuffleBtn.setColorFilter(Theme.DIM)
        shuffleBtn.setOnClickListener {
            val c = act.controller ?: return@setOnClickListener
            c.shuffleModeEnabled = !c.shuffleModeEnabled
            update()
        }
        val prev = icon(act, R.drawable.ic_prev, Theme.TEXT, 26)
        prev.setOnClickListener { act.controller?.seekToPreviousMediaItem() }
        playBtn.setImageResource(R.drawable.ic_play)
        playBtn.setColorFilter(Theme.BG)
        playBtn.background = rounded(Theme.ACCENT, 28, act)
        playBtn.setPadding(act.dp(16), act.dp(16), act.dp(16), act.dp(16))
        playBtn.setOnClickListener { act.toggle() }
        val next = icon(act, R.drawable.ic_next, Theme.TEXT, 26)
        next.setOnClickListener { act.controller?.seekToNextMediaItem() }
        repeatBtn.setImageResource(R.drawable.ic_repeat)
        repeatBtn.setColorFilter(Theme.DIM)
        repeatBtn.setOnClickListener {
            val c = act.controller ?: return@setOnClickListener
            c.repeatMode = when (c.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            update()
        }
        controls.addView(shuffleBtn, LinearLayout.LayoutParams(act.dp(34), act.dp(34)))
        val m1 = LinearLayout.LayoutParams(act.dp(52), act.dp(52))
        m1.leftMargin = act.dp(10)
        m1.rightMargin = act.dp(10)
        controls.addView(prev, m1)
        val m2 = LinearLayout.LayoutParams(act.dp(56), act.dp(56))
        m2.leftMargin = act.dp(8)
        m2.rightMargin = act.dp(8)
        controls.addView(playBtn, m2)
        val m3 = LinearLayout.LayoutParams(act.dp(52), act.dp(52))
        m3.leftMargin = act.dp(10)
        m3.rightMargin = act.dp(10)
        controls.addView(next, m3)
        controls.addView(repeatBtn, LinearLayout.LayoutParams(act.dp(34), act.dp(34)))
        view.addView(controls, cp)

        val extra = LinearLayout(act)
        extra.orientation = LinearLayout.HORIZONTAL
        extra.gravity = Gravity.CENTER
        val ep = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        ep.topMargin = act.dp(12)
        likeBtn.setImageResource(R.drawable.ic_heart)
        likeBtn.setColorFilter(Theme.DIM)
        likeBtn.setOnClickListener { act.toggleLikeCurrent() }
        extra.addView(likeBtn, LinearLayout.LayoutParams(act.dp(34), act.dp(34)))

        val lyrics = icon(act, R.drawable.ic_lyrics, Theme.DIM, 24)
        lyrics.setOnClickListener { act.push(LyricsScreen(act).view) }
        val lp = LinearLayout.LayoutParams(act.dp(34), act.dp(34))
        lp.leftMargin = act.dp(26)
        extra.addView(lyrics, lp)

        val speedBox = LinearLayout(act)
        speedBox.orientation = LinearLayout.VERTICAL
        speedBox.gravity = Gravity.CENTER
        speedLabel.text = "1.0×"
        speedLabel.setTextColor(Theme.DIM)
        speedLabel.textSize = 11f
        speedLabel.gravity = Gravity.CENTER
        val speedIcon = icon(act, R.drawable.ic_speed, Theme.DIM, 22)
        speedBox.addView(speedIcon)
        speedBox.addView(speedLabel)
        speedBox.isClickable = true
        speedBox.setOnClickListener { act.speedDialog() }
        val sp = LinearLayout.LayoutParams(act.dp(40), LinearLayout.LayoutParams.WRAP_CONTENT)
        sp.leftMargin = act.dp(26)
        extra.addView(speedBox, sp)

        val timer = icon(act, R.drawable.ic_timer, Theme.DIM, 24)
        timer.setOnClickListener { act.sleepDialog() }
        val tlp = LinearLayout.LayoutParams(act.dp(34), act.dp(34))
        tlp.leftMargin = act.dp(26)
        extra.addView(timer, tlp)
        view.addView(extra, ep)

        val tools = LinearLayout(act)
        tools.orientation = LinearLayout.HORIZONTAL
        tools.gravity = Gravity.CENTER
        val tp2 = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        tp2.topMargin = act.dp(10)
        abPill = pill(act, "A-B", false)
        abPill.setOnClickListener { act.abDialog() }
        pitchPill = pill(act, "النغمة", false)
        pitchPill.setOnClickListener { act.pitchDialog() }
        val bmPill = pill(act, "الفواصل", false)
        bmPill.setOnClickListener { act.push(BookmarksScreen(act).view) }
        val p1 = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        p1.leftMargin = act.dp(4)
        p1.rightMargin = act.dp(4)
        tools.addView(abPill, p1)
        tools.addView(pitchPill, p1)
        tools.addView(bmPill, p1)
        view.addView(tools, tp2)

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) posText.text = fmtTime(p.toLong())
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                dragging = true
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                dragging = false
                val p = sb?.progress ?: 0
                act.controller?.seekTo(p.toLong())
            }
        })

        emptyHint = label(act, "مفيش مقطع شغال دلوقتي. اختار حاجة من الرئيسية أو البحث.", 13f, Theme.DIM)
        emptyHint.gravity = Gravity.CENTER
        emptyHint.maxLines = 3
        val ehp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        ehp.topMargin = act.dp(10)
        view.addView(emptyHint, ehp)

        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                PlayerHub.addListener(onChange)
                handler.post(ticker)
            }

            override fun onViewDetachedFromWindow(v: View) {
                PlayerHub.removeListener(onChange)
                handler.removeCallbacks(ticker)
            }
        })
        update()
    }

    private fun update() {
        val c = act.controller
        val t = act.currentTrack()
        val md = c?.currentMediaItem?.mediaMetadata
        title.text = md?.title ?: "مفيش حاجة بتشتغل"
        artist.text = md?.artist ?: ""
        if (t?.artwork != lastArt) {
            lastArt = t?.artwork
            Art.load(t?.artwork, art)
        }
        if (!dragging) {
            val d = c?.duration ?: 0L
            if (d > 0 && d < Int.MAX_VALUE.toLong()) {
                seek.max = d.toInt()
                seek.progress = (c?.currentPosition ?: 0L).toInt()
                durText.text = fmtTime(d)
                posText.text = fmtTime(c?.currentPosition ?: 0L)
            }
        }
        playBtn.setImageResource(if (c?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play)
        shuffleBtn.setColorFilter(if (c?.shuffleModeEnabled == true) Theme.ACCENT else Theme.DIM)
        val rm = c?.repeatMode ?: Player.REPEAT_MODE_OFF
        repeatBtn.setColorFilter(if (rm != Player.REPEAT_MODE_OFF) Theme.ACCENT else Theme.DIM)
        val liked = t != null && Auth.isSignedIn() && Likes.contains(t.id)
        likeBtn.setImageResource(if (liked) R.drawable.ic_heart_on else R.drawable.ic_heart)
        likeBtn.setColorFilter(if (liked) Theme.ACCENT else Theme.DIM)
        emptyHint.visibility = if (t == null) View.VISIBLE else View.GONE
        val loopOn = AbLoop.active
        abPill.text = if (loopOn) "A-B شغال" else "A-B"
        abPill.setTextColor(if (loopOn) Theme.BG else Theme.TEXT)
        abPill.background = rounded(if (loopOn) Theme.ACCENT else Theme.SURFACE2, 16, act)
        val semis = Settings.pitch()
        pitchPill.text = if (semis == 0) "النغمة" else "النغمة " + (if (semis > 0) "+$semis" else "$semis")
        pitchPill.setTextColor(if (semis != 0) Theme.BG else Theme.TEXT)
        pitchPill.background = rounded(if (semis != 0) Theme.ACCENT else Theme.SURFACE2, 16, act)
        val speed = c?.playbackParameters?.speed ?: 1f
        speedLabel.text = if (speed == 1f) "1.0×" else String.format("%.1f×", speed)
        speedLabel.setTextColor(if (speed != 1f) Theme.ACCENT else Theme.DIM)
    }
}

class QueueScreen(private val act: MainActivity) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "قائمة التشغيل") { act.back() })

        val body = ListBody(act)
        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val cur = act.controller?.currentMediaItemIndex ?: -1
        val rows = PlayerHub.queue.mapIndexed { i, t ->
            Row(
                t.title, t.artist, t.artwork,
                if (i == cur) "شغال" else fmtTime(t.durationMs),
                highlight = i == cur,
                onLongClick = { act.queueMenu(i) }
            ) {
                act.controller?.seekToDefaultPosition(i)
                act.controller?.play()
                act.back()
            }
        }
        body.show(rows, "القائمة فاضية")
    }
}

class LyricsScreen(private val act: MainActivity) {
    val view = LinearLayout(act)
    private val box = LinearLayout(act)
    private val scroller = android.widget.ScrollView(act)
    private val lines = ArrayList<TextView>()
    private var timed: List<Pair<Long, String>> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            highlight()
            handler.postDelayed(this, 600)
        }
    }

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        val track = act.currentTrack()
        view.addView(topBar(act, "الكلمات") { act.back() })
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(act.dp(20), act.dp(6), act.dp(20), act.dp(40))
        scroller.addView(box)
        view.addView(scroller, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val info = label(act, "بدور على الكلمات...", 14f, Theme.DIM)
        box.addView(info)
        if (track == null) {
            info.text = "مفيش مقطع شغال"
        } else {
        Thread {
            val res = try {
                Lyrics.fetch(track.artist, track.title, track.durationMs / 1000)
            } catch (e: Exception) {
                null
            }
            act.runOnUiThread {
                box.removeAllViews()
                if (res == null) {
                    box.addView(label(act, "مفيش كلمات متاحة للمقطع ده", 14f, Theme.DIM))
                    return@runOnUiThread
                }
                timed = res.first
                if (timed.isNotEmpty()) {
                    for ((_, text) in timed) {
                        val tv = TextView(act)
                        tv.text = text
                        tv.setTextColor(Theme.DIM)
                        tv.textSize = 17f
                        tv.setPadding(0, act.dp(7), 0, act.dp(7))
                        box.addView(tv)
                        lines.add(tv)
                    }
                    handler.post(tick)
                } else {
                    val tv = TextView(act)
                    tv.text = res.second
                    tv.setTextColor(Theme.TEXT)
                    tv.textSize = 15f
                    tv.setLineSpacing(act.dp(6).toFloat(), 1f)
                    box.addView(tv)
                }
            }
        }.start()
        }

        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                handler.removeCallbacks(tick)
            }
        })
    }

    private fun highlight() {
        if (timed.isEmpty() || lines.isEmpty()) return
        val pos = act.controller?.currentPosition ?: return
        var index = 0
        for (i in timed.indices) {
            if (timed[i].first <= pos) index = i else break
        }
        for (i in lines.indices) {
            lines[i].setTextColor(if (i == index) Theme.ACCENT else Theme.DIM)
        }
        val target = lines.getOrNull(index) ?: return
        scroller.smoothScrollTo(0, (target.top - scroller.height / 3).coerceAtLeast(0))
    }
}

package com.motly.scl

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

interface Refreshable {
    fun refresh()
}

fun trackRow(act: MainActivity, t: Track, onPlay: () -> Unit): Row {
    val badge = when {
        t.preview -> "معاينة ٣٠ث"
        t.playable -> fmtTime(t.durationMs)
        else -> "محمي"
    }
    return Row(
        title = t.title,
        subtitle = t.artist,
        art = t.artwork,
        badge = badge,
        onLongClick = { act.trackMenu(t) },
        onClick = {
            if (t.playable) onPlay() else act.toast("المقطع ده محمي ومش متاح للتشغيل")
        }
    )
}

fun playlistRow(act: MainActivity, p: Playlist): Row = Row(
    title = p.title,
    subtitle = p.artist,
    art = p.artwork,
    badge = "${p.count} مقطع",
    onClick = { act.push(PlaylistScreen(act, p.id, p.title).view) }
)

fun userRow(act: MainActivity, u: User): Row = Row(
    title = u.username,
    subtitle = if (u.followers > 0) "${fmtCount(u.followers)} متابع" else "فنان",
    art = u.avatar,
    badge = "${u.trackCount} مقطع",
    onClick = { act.push(ProfileScreen(act, u.id, u.username).view) }
)

fun headerRow(act: MainActivity, text: String, action: View? = null): LinearLayout {
    val row = LinearLayout(act).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(act.dp(16), act.dp(14), act.dp(16), act.dp(8))
    }
    val t = label(act, text, 21f, Theme.TEXT, true)
    row.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    if (action != null) row.addView(action)
    return row
}

fun topBar(act: MainActivity, title: String, onBack: () -> Unit): LinearLayout {
    val row = LinearLayout(act).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(act.dp(8), act.dp(10), act.dp(16), act.dp(6))
    }
    val back = icon(act, R.drawable.ic_back, Theme.TEXT, 22)
    back.setOnClickListener { onBack() }
    row.addView(back, LinearLayout.LayoutParams(act.dp(40), act.dp(40)))
    row.addView(label(act, title, 17f, Theme.TEXT, true),
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    return row
}

fun pill(act: MainActivity, text: String, on: Boolean): TextView = TextView(act).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    setPadding(act.dp(14), act.dp(7), act.dp(14), act.dp(7))
    isClickable = true
    setTextColor(if (on) Theme.BG else Theme.TEXT)
    background = rounded(if (on) Theme.ACCENT else Theme.SURFACE2, 16, act)
}

fun primaryButton(act: android.content.Context, text: String, onClick: () -> Unit): TextView =
    TextView(act).apply {
        this.text = text
        setTextColor(Theme.BG)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(act.dp(20), act.dp(10), act.dp(20), act.dp(10))
        background = rounded(Theme.ACCENT, 20, act)
        isClickable = true
        setOnClickListener { onClick() }
    }

class HomeScreen(private val act: MainActivity) : Refreshable {
    val view = LinearLayout(act)
    private val chips = ArrayList<TextView>()
    private var selected = 0
    private val options = listOf(
        "الترند" to "",
        "راب" to "راب",
        "مهرجانات" to "مهرجانات",
        "لو فاي" to "lofi",
        "إلكتروني" to "electronic",
        "عربي" to "عربي"
    )

    private val body = PagedList(act, "مفيش نتايج") { page ->
        val q = options[selected].second
        if (q.isEmpty()) {
            if (page > 0) emptyList()
            else Net.charts("soundcloud:genres:all-music", 50).map { t ->
                trackRow(act, t) { act.playQueue(listOf(t), t.id) }
            }
        } else {
            val tracks = Net.searchTracks(q, page * 30)
            tracks.map { t -> trackRow(act, t) { act.playQueue(tracks, t.id) } }
        }
    }

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        val settings = icon(act, R.drawable.ic_settings, Theme.DIM, 22)
        settings.setOnClickListener { act.push(SettingsScreen(act).view) }
        settings.layoutParams = LinearLayout.LayoutParams(act.dp(36), act.dp(36))
        view.addView(headerRow(act, "الرئيسية", settings))

        val scroller = android.widget.HorizontalScrollView(act)
        scroller.isHorizontalScrollBarEnabled = false
        val chipRow = LinearLayout(act)
        chipRow.orientation = LinearLayout.HORIZONTAL
        chipRow.setPadding(act.dp(12), 0, act.dp(12), act.dp(8))
        scroller.addView(chipRow)
        view.addView(scroller, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        for ((i, o) in options.withIndex()) {
            val chip = pill(act, o.first, i == 0)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.rightMargin = act.dp(8)
            chipRow.addView(chip, lp)
            chips.add(chip)
            chip.setOnClickListener {
                selected = i
                paintChips()
                body.reload()
            }
        }

        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        body.start()
    }

    private fun paintChips() {
        for ((i, c) in chips.withIndex()) {
            val on = i == selected
            c.setTextColor(if (on) Theme.BG else Theme.TEXT)
            c.background = rounded(if (on) Theme.ACCENT else Theme.SURFACE2, 16, act)
        }
    }

    override fun refresh() = body.reload()
}

class FeedScreen(private val act: MainActivity) : Refreshable {
    val view = LinearLayout(act)
    private val holder = FrameLayout(act)
    private var body: PagedList? = null

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(headerRow(act, "الفييد"))
        view.addView(holder, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        build()
    }

    private fun build() {
        holder.removeAllViews()
        if (!Auth.isSignedIn()) {
            body = null
            val box = LinearLayout(act)
            box.orientation = LinearLayout.VERTICAL
            box.gravity = Gravity.CENTER
            box.setPadding(act.dp(28), 0, act.dp(28), 0)
            val t = label(act, "الفييد بيوريك اللي بيحصل عند الفنانين اللي بتتابعهم", 14f, Theme.DIM)
            t.gravity = Gravity.CENTER
            t.maxLines = 3
            box.addView(t)
            val b = primaryButton(act, "سجّل الدخول بحساب ساوند كلاود") { act.signIn() }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = act.dp(16)
            box.addView(b, lp)
            holder.addView(box, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            return
        }
        val list = PagedList(act, "مفيش حاجة جديدة في الفييد") { page ->
            val tracks = Net.feedTracks(page)
            tracks.map { t -> trackRow(act, t) { act.playQueue(tracks, t.id) } }
        }
        body = list
        holder.addView(list.view, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        list.start()
    }

    override fun refresh() {
        if (body == null) build() else body?.reload()
    }
}

class SearchScreen(private val act: MainActivity) : Refreshable {
    val view = LinearLayout(act)
    private val input = EditText(act)
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var mode = 0
    private var activeQuery = ""
    private val tabs = ArrayList<TextView>()

    private val body = PagedList(act, "مفيش نتايج") { page ->
        val q = activeQuery
        if (q.isEmpty()) emptyList()
        else when (mode) {
            0 -> {
                val tracks = Net.searchTracks(q, page * 30)
                tracks.map { t -> trackRow(act, t) { act.playQueue(tracks, t.id) } }
            }
            1 -> Net.searchPlaylists(q, page * 30).map { p -> playlistRow(act, p) }
            else -> Net.searchUsers(q, page * 30).map { u -> userRow(act, u) }
        }
    }

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)

        input.hint = "ابحث عن مقطع أو فنان أو قائمة"
        input.setTextColor(Theme.TEXT)
        input.setHintTextColor(Theme.DIM)
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        input.setSingleLine(true)
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        input.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(10))
        input.background = rounded(Theme.SURFACE2, 20, act)
        val ip = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        ip.leftMargin = act.dp(16)
        ip.rightMargin = act.dp(16)
        ip.topMargin = act.dp(14)
        view.addView(input, ip)

        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(6))
        for ((i, name) in listOf("مقاطع", "قوائم التشغيل", "فنانين").withIndex()) {
            val t = pill(act, name, i == 0)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.rightMargin = act.dp(8)
            row.addView(t, lp)
            tabs.add(t)
            t.setOnClickListener {
                mode = i
                paintTabs()
                body.reload()
            }
        }
        view.addView(row)

        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                pending?.let { handler.removeCallbacks(it) }
                val text = s?.toString()?.trim() ?: ""
                if (text.startsWith("http") || text.contains("soundcloud.com/")) {
                    input.setText("")
                    act.openLink(text)
                    return
                }
                val r = Runnable {
                    activeQuery = text
                    body.reload()
                }
                pending = r
                handler.postDelayed(r, 450)
            }
        })
    }

    private fun paintTabs() {
        for ((i, t) in tabs.withIndex()) {
            val on = i == mode
            t.setTextColor(if (on) Theme.BG else Theme.TEXT)
            t.background = rounded(if (on) Theme.ACCENT else Theme.SURFACE2, 16, act)
        }
    }

    override fun refresh() {}
}

class LibraryScreen(private val act: MainActivity) : Refreshable {
    val view = LinearLayout(act)
    private val body = ListBody(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        val gear = icon(act, R.drawable.ic_settings, Theme.DIM, 22)
        gear.setOnClickListener { act.push(SettingsScreen(act).view) }
        gear.layoutParams = LinearLayout.LayoutParams(act.dp(36), act.dp(36))
        view.addView(headerRow(act, "مكتبتي", gear))
        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        refresh()
    }

    override fun refresh() {
        val rows = ArrayList<Row>()
        if (Auth.isSignedIn()) {
            rows.add(Row("أغاني معجب بها", "من حسابك على ساوند كلاود", null, "", round = true) {
                act.push(TrackListScreen(act, "أغاني معجب بها") { page -> Net.likedTracks(page) }.view)
            })
            rows.add(Row("قوائم التشغيل بتاعي", "قوائمك على ساوند كلاود", null, "", round = true) {
                act.push(PlaylistListScreen(act, "قوائم التشغيل بتاعي") { page -> Net.myPlaylists(page) }.view)
            })
            val meId = Auth.me?.id ?: 0L
            if (meId > 0) {
                rows.add(Row("مقاطعي", "اللي رفعته على ساوند كلاود", null, "", round = true) {
                    act.push(TrackListScreen(act, "مقاطعي") { page -> Net.userTracks(meId, page * 30) }.view)
                })
            }
            rows.add(Row("سجل الاستماع", "آخر اللي سمعته في التطبيق", null, "", round = true) {
                act.push(HistoryScreen(act).view)
            })
            val me = Auth.me
            rows.add(Row(
                if (me != null) me.username else "حسابي",
                if (me?.isGoPlus == true) "اشتراك Go+ شغال" else "حساب ساوند كلاود",
                me?.avatar, "الملف", round = true
            ) {
                if (me != null) act.push(ProfileScreen(act, me.id, me.username, true).view)
            })
        } else {
            rows.add(Row("سجّل الدخول بحساب ساوند كلاود", "عشان الإعجابات والفييد وقوائمك", null, "", round = true) {
                act.signIn()
            })
            rows.add(Row("سجل الاستماع", "آخر اللي سمعته في التطبيق", null, "", round = true) {
                act.push(HistoryScreen(act).view)
            })
        }
        rows.add(Row("الإعدادات", "الجودة، المكافئ، الكاش، المظهر والمزيد", null, "", round = true) {
            act.push(SettingsScreen(act).view)
        })
        body.show(rows, "مفيش حاجة هنا")
    }
}

class HistoryScreen(private val act: MainActivity) {
    val view = LinearLayout(act)
    private val body = ListBody(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        val clear = TextView(act).apply {
            text = "امسح"
            setTextColor(Theme.ACCENT)
            textSize = 13f
            setPadding(act.dp(10), act.dp(6), act.dp(10), act.dp(6))
            isClickable = true
            setOnClickListener {
                Store.clearHistory()
                act.toast("اتمسح السجل")
                act.back()
            }
        }
        view.addView(topBar(act, "سجل الاستماع") { act.back() })
        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val items = Store.history()
        val rows = items.map { o ->
            val id = o.optLong("id", 0L)
            val title = o.optString("title", "")
            val artist = o.optString("artist", "")
            val art = o.optString("art", "").let { if (it.isEmpty()) null else it }
            val dur = o.optLong("dur", 0L)
            Row(title, artist, art, fmtTime(dur)) {
                act.loadAndPlay(id, title)
            }
        }
        body.show(rows, "لسه مسمعتش حاجة، ابدأ من الرئيسية")
        // clear button lives in the header row
        val header = view.getChildAt(0) as LinearLayout
        header.addView(clear)
    }
}

class TrackListScreen(
    private val act: MainActivity,
    private val title: String,
    private val loader: (Int) -> List<Track>
) {
    val view = LinearLayout(act)
    private val loaded = ArrayList<Track>()

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, title) { act.back() })
        val body = PagedList(act, "مفيش حاجة هنا") { page ->
            val tracks = loader(page)
            loaded.addAll(tracks)
            tracks.map { t -> trackRow(act, t) { act.playQueue(loaded, t.id) } }
        }
        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        body.start()
    }
}

class PlaylistListScreen(
    private val act: MainActivity,
    private val title: String,
    private val loader: (Int) -> List<Playlist>
) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, title) { act.back() })
        val body = PagedList(act, "مفيش قوائم هنا") { page ->
            loader(page).map { p -> playlistRow(act, p) }
        }
        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        body.start()
    }
}

class PlaylistScreen(
    private val act: MainActivity,
    private val playlistId: Long,
    private val titleHint: String
) {
    val view = LinearLayout(act)
    private val body = ListBody(act)
    private val art = ImageView(act)
    private val name = TextView(act)
    private val meta = TextView(act)
    private val playAll = TextView(act)
    private val shuffleAll = TextView(act)
    private var tracks: List<Track> = emptyList()

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "قائمة تشغيل") { act.back() })

        val head = LinearLayout(act)
        head.orientation = LinearLayout.HORIZONTAL
        head.setPadding(act.dp(16), act.dp(4), act.dp(16), act.dp(10))
        art.layoutParams = LinearLayout.LayoutParams(act.dp(96), act.dp(96))
        art.scaleType = ImageView.ScaleType.CENTER_CROP
        art.setBackgroundColor(Theme.SURFACE2)
        head.addView(art)

        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(act.dp(14), 0, 0, 0)
        name.setTextColor(Theme.TEXT)
        name.textSize = 17f
        name.setTypeface(name.typeface, Typeface.BOLD)
        name.maxLines = 2
        name.ellipsize = android.text.TextUtils.TruncateAt.END
        name.text = titleHint
        meta.setTextColor(Theme.DIM)
        meta.textSize = 12.5f
        meta.text = "بيتحمّل..."
        playAll.text = "شغّل الكل"
        playAll.setTextColor(Theme.BG)
        playAll.textSize = 13f
        playAll.setTypeface(playAll.typeface, Typeface.BOLD)
        playAll.setPadding(act.dp(16), act.dp(8), act.dp(16), act.dp(8))
        playAll.background = rounded(Theme.ACCENT, 18, act)
        playAll.isClickable = true
        playAll.setOnClickListener {
            if (tracks.isNotEmpty()) act.playQueue(tracks, tracks.first().id)
        }
        shuffleAll.text = "عشوائي"
        shuffleAll.setTextColor(Theme.TEXT)
        shuffleAll.textSize = 13f
        shuffleAll.setPadding(act.dp(16), act.dp(8), act.dp(16), act.dp(8))
        shuffleAll.background = rounded(Theme.SURFACE2, 18, act)
        shuffleAll.isClickable = true
        shuffleAll.setOnClickListener {
            if (tracks.isEmpty()) return@setOnClickListener
            val s = tracks.shuffled()
            act.playQueue(s, s.first().id)
        }
        val btnRow = LinearLayout(act)
        btnRow.orientation = LinearLayout.HORIZONTAL
        val b1 = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        b1.topMargin = act.dp(10)
        b1.rightMargin = act.dp(8)
        btnRow.addView(playAll, b1)
        val b2 = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        b2.topMargin = act.dp(10)
        btnRow.addView(shuffleAll, b2)
        col.addView(name)
        col.addView(meta)
        col.addView(btnRow)
        head.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        view.addView(head)

        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        body.loading(true)
        Thread {
            try {
                val p = Net.playlist(playlistId)
                act.runOnUiThread {
                    if (p == null) {
                        body.show(emptyList(), "مش قادر أفتح القائمة")
                        return@runOnUiThread
                    }
                    tracks = p.tracks
                    name.text = p.title
                    meta.text = "${p.tracks.size} مقطع · ${p.artist}"
                    Art.load(p.artwork, art)
                    body.show(p.tracks.map { t ->
                        trackRow(act, t) { act.playQueue(p.tracks, t.id) }
                    }, "القائمة فاضية")
                }
            } catch (e: Exception) {
                act.runOnUiThread { body.show(emptyList(), "مشكلة في الاتصال، جرب تاني") }
            }
        }.start()
    }
}

class ProfileScreen(
    private val act: MainActivity,
    private val userId: Long,
    private val nameHint: String = "",
    private val isMe: Boolean = false
) {
    val view = LinearLayout(act)
    private val avatar = ImageView(act)
    private val name = TextView(act)
    private val meta = TextView(act)
    private val follow = TextView(act)
    private val tabs = ArrayList<TextView>()
    private var tab = 0
    private var following = false
    private var loadedUser: User? = null

    private val body = PagedList(act, "مفيش حاجة هنا") { page ->
        if (tab == 0) {
            val tracks = Net.userTracks(userId, page * 30)
            tracks.map { t -> trackRow(act, t) { act.playQueue(tracks, t.id) } }
        } else {
            Net.userPlaylists(userId, page * 30).map { p -> playlistRow(act, p) }
        }
    }

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, if (nameHint.isEmpty()) "الفنان" else nameHint) { act.back() })

        val head = LinearLayout(act)
        head.orientation = LinearLayout.HORIZONTAL
        head.setPadding(act.dp(16), act.dp(6), act.dp(16), act.dp(10))
        head.gravity = Gravity.CENTER_VERTICAL
        avatar.layoutParams = LinearLayout.LayoutParams(act.dp(78), act.dp(78))
        avatar.scaleType = ImageView.ScaleType.CENTER_CROP
        avatar.background = rounded(Theme.SURFACE2, 39, act)
        head.addView(avatar)

        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(act.dp(14), 0, 0, 0)
        name.setTextColor(Theme.TEXT)
        name.textSize = 18f
        name.setTypeface(name.typeface, Typeface.BOLD)
        name.text = nameHint
        meta.setTextColor(Theme.DIM)
        meta.textSize = 12.5f
        meta.text = ""
        col.addView(name)
        col.addView(meta)
        follow.setTextColor(Theme.TEXT)
        follow.textSize = 13f
        follow.setPadding(act.dp(16), act.dp(7), act.dp(16), act.dp(7))
        follow.background = rounded(Theme.SURFACE2, 18, act)
        follow.isClickable = true
        follow.visibility = View.GONE
        val fp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        fp.topMargin = act.dp(8)
        col.addView(follow, fp)
        head.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        view.addView(head)

        val tabRow = LinearLayout(act)
        tabRow.orientation = LinearLayout.HORIZONTAL
        tabRow.setPadding(act.dp(16), 0, act.dp(16), act.dp(6))
        for ((i, t) in listOf("مقاطع", "قوائم التشغيل").withIndex()) {
            val p = pill(act, t, i == 0)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.rightMargin = act.dp(8)
            tabRow.addView(p, lp)
            tabs.add(p)
            p.setOnClickListener {
                tab = i
                paintTabs()
                body.reload()
            }
        }
        view.addView(tabRow)

        view.addView(body.view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        body.start()

        follow.setOnClickListener { toggleFollow() }

        Thread {
            val u = try {
                Net.user(userId)
            } catch (e: Exception) {
                null
            }
            var isFollowing = false
            if (u != null && Auth.isSignedIn() && !isMe) {
                isFollowing = try {
                    Net.isFollowing(userId)
                } catch (e: Exception) {
                    false
                }
            }
            act.runOnUiThread {
                if (u == null) {
                    meta.text = "مش قادر أجيب بيانات الفنان"
                    return@runOnUiThread
                }
                loadedUser = u
                following = isFollowing
                name.text = u.username
                meta.text = buildString {
                    append("${fmtCount(u.followers)} متابع")
                    if (u.trackCount > 0) append(" · ${u.trackCount} مقطع")
                    if (u.isGoPlus) append(" · Go+")
                }
                Art.load(u.avatar, avatar)
                if (Auth.isSignedIn() && !isMe) {
                    follow.visibility = View.VISIBLE
                    paintFollow()
                }
            }
        }.start()
    }

    private fun paintTabs() {
        for ((i, t) in tabs.withIndex()) {
            val on = i == tab
            t.setTextColor(if (on) Theme.BG else Theme.TEXT)
            t.background = rounded(if (on) Theme.ACCENT else Theme.SURFACE2, 16, act)
        }
    }

    private fun paintFollow() {
        follow.text = if (following) "متابَع" else "متابعة"
        follow.setTextColor(if (following) Theme.DIM else Theme.BG)
        follow.background = rounded(if (following) Theme.SURFACE2 else Theme.ACCENT, 18, act)
    }

    private fun toggleFollow() {
        val target = !following
        follow.isEnabled = false
        Thread {
            val ok = try {
                Net.follow(userId, target)
                true
            } catch (e: Exception) {
                false
            }
            act.runOnUiThread {
                follow.isEnabled = true
                if (ok) {
                    following = target
                    paintFollow()
                    act.toast(if (target) "بقيت بتتابع ${loadedUser?.username ?: ""}" else "شيلت المتابعة")
                } else {
                    act.toast("مش قادر أغيّر المتابعة، جرب تاني")
                }
            }
        }.start()
    }
}

class SettingsScreen(private val act: MainActivity) {
    val view = LinearLayout(act)

    init {
        view.orientation = LinearLayout.VERTICAL
        view.setBackgroundColor(Theme.BG)
        view.addView(topBar(act, "الإعدادات") { act.back() })

        if (Auth.isSignedIn()) {
            val me = Auth.me
            val box = LinearLayout(act)
            box.orientation = LinearLayout.HORIZONTAL
            box.gravity = Gravity.CENTER_VERTICAL
            box.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(10))
            val av = ImageView(act)
            av.layoutParams = LinearLayout.LayoutParams(act.dp(52), act.dp(52))
            av.scaleType = ImageView.ScaleType.CENTER_CROP
            Art.load(me?.avatar, av)
            box.addView(av)
            val col = LinearLayout(act)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(act.dp(12), 0, 0, 0)
            col.addView(label(act, me?.username ?: "حساب ساوند كلاود", 15f, Theme.TEXT, true))
            val plan = when {
                me == null -> "متصل"
                me.isGoPlus -> "Go+ شغال"
                else -> "حساب مجاني"
            }
            col.addView(label(act, plan, 12.5f, Theme.DIM))
            box.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            view.addView(box)
        } else {
            val box = LinearLayout(act)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(act.dp(16), act.dp(10), act.dp(16), act.dp(14))
            box.addView(label(act, "مش مسجل دخول", 15f, Theme.TEXT, true))
            val t = label(act, "سجّل الدخول عشان الإعجابات والفييد وقوائم التشغيل بتاعتك", 12.5f, Theme.DIM)
            t.maxLines = 2
            box.addView(t)
            val b = primaryButton(act, "تسجيل الدخول") { act.signIn() }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = act.dp(12)
            box.addView(b, lp)
            view.addView(box)
        }
        view.addView(hline(act))

        view.addView(settingsRow(act, "جودة الصوت", qualityName()) {
            showChoice(act, "جودة الصوت", listOf("تلقائي", "عالي (٢٥٦)", "عادي (١٦٠)", "منخفض (٩٦)")) { i ->
                Settings.setQuality(i)
                act.toast("الجودة: " + listOf("تلقائي", "عالي", "عادي", "منخفض")[i])
                act.recreate()
            }
        })
        view.addView(settingsRow(act, "المظهر", Theme.palettes.getOrElse(Settings.theme()) { Theme.palettes[0] }.name) {
            act.push(ThemeScreen(act).view)
        })
        view.addView(settingsRow(act, "مكافئ الصوت", if (Settings.eqEnabled()) "شغال" else "مقفول") {
            act.push(EqScreen(act).view)
        })
        view.addView(settingsRow(act, "كاش الصوت", "${Settings.cacheMb()} ميجا") {
            act.push(CacheScreen(act).view)
        })
        view.addView(settingsRow(act, "الوضع الخفيف", "") {
            act.push(UltraLiteScreen(act).view)
        })
        view.addView(settingsRow(act, "فيد بين المقاطع", if (Settings.fadeSec() == 0) "مقفول" else "${Settings.fadeSec()} ثواني") {
            act.fadeDialog()
        })
        view.addView(settingsRow(act, "جهاز الصوت", "من إشعار التشغيل أو النظام") {
            act.toast("اختار جهاز الصوت من إشعار التشغيل أو من إعدادات البلوتوث")
        })
        view.addView(settingsRow(act, "تحديث التطبيق", "نسخة " + BuildConfig.VERSION_NAME) {
            act.checkUpdate()
        })
        if (Auth.isSignedIn()) {
            view.addView(settingsRow(act, "سجل ساوند كلاود", "اللي سمعته على ساوند كلاود") {
                act.push(PlayHistoryScreen(act).view)
            })
        }
        view.addView(settingLine("نسخة التطبيق", BuildConfig.VERSION_NAME))
        view.addView(settingLine("المصدر", "SoundCloud"))
        view.addView(settingLine("التشغيل في الخلفية", "شغال"))

        if (!Auth.isSignedIn()) {
            view.addView(settingsRow(act, "تسجيل الدخول بتوكن يدوي", "لو مش عايز تمر على المتصفح") {
                act.tokenDialog()
            })
        } else if (Auth.tokenMode()) {
            view.addView(settingsRow(act, "متصل بتوكن يدوي", "الدخول ده مش عن طريق المتصفح") {
                act.toast("امسح الدخول من تحت لو عايز تغيّره")
            })
        }

        if (Auth.isSignedIn()) {
            val out = TextView(act)
            out.text = "تسجيل الخروج"
            out.setTextColor(Theme.ACCENT)
            out.textSize = 14f
            out.setPadding(act.dp(16), act.dp(14), act.dp(16), act.dp(14))
            out.isClickable = true
            out.setOnClickListener {
                Auth.signOut()
                act.onAuthChanged()
                act.toast("خرجت من الحساب")
            }
            view.addView(out)
        }

        val clear = TextView(act)
        clear.text = "مسح سجل الاستماع"
        clear.setTextColor(Theme.ACCENT)
        clear.textSize = 14f
        clear.setPadding(act.dp(16), act.dp(14), act.dp(16), act.dp(14))
        clear.isClickable = true
        clear.setOnClickListener {
            Store.clearHistory()
            act.toast("اتمسح السجل")
        }
        view.addView(clear)

        val about = TextView(act)
        about.setTextColor(Theme.DIM)
        about.textSize = 13f
        about.setLineSpacing(act.dp(4).toFloat(), 1f)
        about.setPadding(act.dp(16), act.dp(16), act.dp(16), act.dp(16))
        about.text = "مشغل ساوند كلاود خفيف للأندرويد. بيشغّل من ساوند كلاود مباشرة، من غير إعلانات ولا تتبّع جوه التطبيق."
        view.addView(about)
    }

    private fun qualityName(): String = listOf("تلقائي", "عالي (٢٥٦)", "عادي (١٦٠)", "منخفض (٩٦)").getOrElse(Settings.quality()) { "تلقائي" }

    private fun settingLine(k: String, v: String): LinearLayout {
        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(act.dp(16), act.dp(14), act.dp(16), act.dp(14))
        val a = label(act, k, 14.5f, Theme.TEXT)
        val b = label(act, v, 13f, Theme.DIM)
        row.addView(a, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(b)
        return row
    }
}

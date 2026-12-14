package com.motly.scl

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.net.URLEncoder
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    var controller: MediaController? = null
        private set

    private lateinit var content: FrameLayout
    private lateinit var chrome: LinearLayout
    private lateinit var bar: LinearLayout
    private lateinit var nav: LinearLayout
    private lateinit var barArt: ImageView
    private lateinit var barTitle: TextView
    private lateinit var barArtist: TextView
    private lateinit var barPlay: ImageView
    private val tabIcons = ArrayList<ImageView>()
    private val tabLabels = ArrayList<TextView>()
    private val screens = arrayOfNulls<View>(4)
    private var currentTab = 0
    private val handler = Handler(Looper.getMainLooper())
    private var sleepTask: Runnable? = null

    private class Entry(val v: View, val full: Boolean)
    private val stack = ArrayList<Entry>()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refreshBar()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            currentTrack()?.let { Store.addHistory(it) }
            refreshBar()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Net.init(this)
        Store.init(this)
        Settings.init(this)
        Bookmarks.init(this)
        Theme.apply(Settings.theme())
        Auth.init(this)

        val root = FrameLayout(this)
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setBackgroundColor(Theme.BG)

        chrome = LinearLayout(this)
        chrome.orientation = LinearLayout.VERTICAL

        content = FrameLayout(this)
        chrome.addView(content, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        bar = buildBar()
        chrome.addView(bar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(60)))
        nav = buildNav()
        chrome.addView(nav, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(58)))

        root.addView(chrome, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }

        connect()
        selectTab(0)
        handler.post(loopTicker)

        if (Auth.isSignedIn()) {
            Thread {
                Auth.restoreProfile()
                Likes.load()
                runOnUiThread { refreshBar() }
            }.start()
        }
    }

    private fun buildBar(): LinearLayout {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(12), dp(6), dp(12), dp(6))
        bar.setBackgroundColor(Theme.SURFACE)
        bar.isClickable = true
        bar.setOnClickListener { openPlayer() }

        barArt = ImageView(this)
        barArt.scaleType = ImageView.ScaleType.CENTER_CROP
        barArt.setBackgroundColor(Theme.SURFACE2)
        bar.addView(barArt, LinearLayout.LayoutParams(dp(44), dp(44)))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), 0, dp(8), 0)
        barTitle = label(this, "مفيش حاجة بتشتغل", 13.5f, Theme.TEXT, true)
        barArtist = label(this, "دوس على أي مقطع تسمعه", 11.5f, Theme.DIM)
        col.addView(barTitle)
        col.addView(barArtist)
        bar.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        barPlay = icon(this, R.drawable.ic_play, Theme.TEXT, 24)
        barPlay.setOnClickListener { toggle() }
        bar.addView(barPlay, LinearLayout.LayoutParams(dp(40), dp(40)))

        val next = icon(this, R.drawable.ic_next, Theme.TEXT, 22)
        next.setOnClickListener { controller?.seekToNextMediaItem() }
        bar.addView(next, LinearLayout.LayoutParams(dp(40), dp(40)))
        return bar
    }

    private fun buildNav(): LinearLayout {
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.setBackgroundColor(Theme.SURFACE)
        nav.gravity = Gravity.CENTER_VERTICAL
        val defs = listOf(
            Triple(R.drawable.ic_home, "الرئيسية", 0),
            Triple(R.drawable.ic_search, "بحث", 1),
            Triple(R.drawable.ic_library, "مكتبتي", 2),
            Triple(R.drawable.ic_feed, "الفييد", 3)
        )
        for (d in defs) {
            val tab = LinearLayout(this)
            tab.orientation = LinearLayout.VERTICAL
            tab.gravity = Gravity.CENTER
            tab.isClickable = true
            val ic = icon(this, d.first, Theme.DIM, 21)
            val lb = label(this, d.second, 10.5f, Theme.DIM)
            lb.gravity = Gravity.CENTER
            tab.addView(ic)
            tab.addView(lb)
            tab.setOnClickListener { selectTab(d.third) }
            nav.addView(tab, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            tabIcons.add(ic)
            tabLabels.add(lb)
        }
        return nav
    }

    fun selectTab(i: Int) {
        currentTab = i
        var v = screens[i]
        if (v == null) {
            v = when (i) {
                0 -> HomeScreen(this).view
                1 -> SearchScreen(this).view
                2 -> LibraryScreen(this).view
                else -> FeedScreen(this).view
            }
            screens[i] = v
        }
        (v as? Refreshable)?.refresh()
        stack.clear()
        stack.add(Entry(v, false))
        showTop()
        paintTabs(i)
    }

    private fun paintTabs(selected: Int) {
        for (i in tabIcons.indices) {
            val on = i == selected
            tabIcons[i].setColorFilter(if (on) Theme.ACCENT else Theme.DIM)
            tabLabels[i].setTextColor(if (on) Theme.ACCENT else Theme.DIM)
        }
    }

    private fun showTop() {
        if (stack.isEmpty()) return
        val e = stack[stack.size - 1]
        content.removeAllViews()
        content.addView(e.v, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // Full-screen routes hide only the player bar and the tab bar. Hiding the container
        // that holds the pushed screen itself would leave the screen blank.
        chrome.visibility = View.VISIBLE
        content.visibility = View.VISIBLE
        bar.visibility = if (e.full) View.GONE else View.VISIBLE
        nav.visibility = if (e.full) View.GONE else View.VISIBLE
    }

    fun push(v: View, full: Boolean = false) {
        stack.add(Entry(v, full))
        showTop()
    }

    fun back() {
        if (stack.size > 1) {
            stack.removeAt(stack.size - 1)
            showTop()
        }
    }

    private fun openPlayer() {
        push(PlayerScreen(this).view, true)
    }

    override fun onBackPressed() {
        if (stack.size > 1) back() else super.onBackPressed()
    }

    private fun connect() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            try {
                val c = future.get()
                controller = c
                c.addListener(listener)
                refreshBar()
            } catch (e: Exception) {
                toast("تعذر تشغيل المشغل")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun currentTrack(): Track? {
        val c = controller ?: return null
        val idx = c.currentMediaItemIndex
        if (idx < 0) return null
        return PlayerHub.queue.getOrNull(idx)
    }

    fun buildItem(t: Track): MediaItem? {
        val stream = Net.playableStream(t) ?: return null
        val md = MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist)
        t.artwork?.let { md.setArtworkUri(Uri.parse(it)) }
        val mime = when {
            stream.second -> MimeTypes.APPLICATION_M3U8
            stream.first.endsWith(".mp3") -> MimeTypes.AUDIO_MPEG
            else -> null
        }
        val builder = MediaItem.Builder()
            .setMediaId(t.id.toString())
            .setUri(stream.first)
            .setMediaMetadata(md.build())
        if (mime != null) builder.setMimeType(mime)
        return builder.build()
    }

    fun playQueue(tracks: List<Track>, startId: Long) {
        val c = controller
        if (c == null) {
            toast("المشغل لسه بيجهز، جرب تاني")
            return
        }
        if (tracks.isEmpty()) {
            toast("مفيش مقاطع هنا")
            return
        }
        val list = tracks.take(120)
        toast("بيجهز...")
        Thread {
            val pool = Executors.newFixedThreadPool(6)
            val futures = list.map { t ->
                pool.submit(Callable {
                    try {
                        buildItem(t)
                    } catch (e: Exception) {
                        null
                    }
                })
            }
            val items = ArrayList<MediaItem>()
            val kept = ArrayList<Track>()
            for ((i, f) in futures.withIndex()) {
                val item = try {
                    f.get()
                } catch (e: Exception) {
                    null
                } ?: continue
                items.add(item)
                kept.add(list[i])
            }
            pool.shutdown()
            var startIdx = kept.indexOfFirst { it.id == startId }
            if (startIdx < 0) startIdx = 0
            val finalStart = startIdx
            runOnUiThread {
                if (items.isEmpty()) {
                    toast("مفيش مقاطع قابلة للتشغيل هنا")
                    return@runOnUiThread
                }
                PlayerHub.queue = kept
                try {
                    c.setMediaItems(items, finalStart, 0L)
                    c.prepare()
                    c.play()
                    Store.addHistory(kept[finalStart])
                } catch (e: Exception) {
                    toast("مش قادر يشغل المقطع")
                }
                refreshBar()
            }
        }.start()
    }

    fun loadAndPlay(id: Long, title: String) {
        toast("بيجهز: $title")
        Thread {
            try {
                val t = Net.trackById(id)
                runOnUiThread {
                    if (t == null) toast("المقطع مش متاح") else playQueue(listOf(t), t.id)
                }
            } catch (e: Exception) {
                runOnUiThread { toast("مشكلة في الاتصال، جرب تاني") }
            }
        }.start()
    }

    // ---------- track actions ----------

    fun trackMenu(t: Track) {
        val items = ArrayList<Pair<String, () -> Unit>>()
        items.add("شغّل دلوقتي" to { playQueue(listOf(t), t.id) })
        if ((controller?.mediaItemCount ?: 0) > 0) {
            items.add("شغّل بعد الحالي" to { insertTrack(t, true) })
            items.add("أضف لآخر الطابور" to { insertTrack(t, false) })
        }
        if (Auth.isSignedIn()) {
            val liked = Likes.contains(t.id)
            items.add((if (liked) "شيل الإعجاب" else "اعمل إعجاب") to { toggleLike(t) })
        } else {
            items.add("سجّل الدخول للإعجاب" to { signIn() })
        }
        if (t.userId > 0) items.add("افتح صفحة الفنان" to { openUser(t.userId, t.artist) })
        items.add("مقاطع مشابهة" to {
            push(TrackListScreen(this, "مقاطع مشابهة") { page ->
                if (page == 0) Net.related(t.id) else emptyList()
            }.view)
        })
        items.add("انسخ الرابط" to { copyLink(t) })
        items.add("شارك" to { shareLink(t) })
        showSheet(this, t.title, items)
    }

    private fun insertTrack(t: Track, next: Boolean) {
        val c = controller ?: return
        Thread {
            val item = try {
                buildItem(t)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (item == null) {
                    toast("المقطع مش متاح")
                    return@runOnUiThread
                }
                val count = c.mediaItemCount
                if (count == 0) {
                    PlayerHub.queue = listOf(t)
                    c.setMediaItem(item)
                    c.prepare()
                    PlayerHub.fire()
                    toast("اتحط في الطابور")
                    return@runOnUiThread
                }
                val idx = if (next) (c.currentMediaItemIndex + 1).coerceIn(0, count) else count
                val q = PlayerHub.queue.toMutableList()
                while (q.size < count) q.add(t)
                q.add(idx.coerceIn(0, q.size), t)
                PlayerHub.queue = q
                try {
                    c.addMediaItem(idx, item)
                    toast(if (next) "هيشغّل بعد الحالي" else "اتضاف لآخر الطابور")
                } catch (e: Exception) {
                    toast("مش قادر أضيف المقطع")
                }
                PlayerHub.fire()
            }
        }.start()
    }

    fun queueMenu(index: Int) {
        val c = controller ?: return
        val items = ArrayList<Pair<String, () -> Unit>>()
        items.add("شغّل المقطع ده" to {
            c.seekToDefaultPosition(index)
            c.play()
            back()
        })
        if (index > 0) items.add("طلّع فوق" to { moveItem(index, index - 1) })
        if (index < c.mediaItemCount - 1) items.add("نزّل تحت" to { moveItem(index, index + 1) })
        items.add("شيل من الطابور" to { removeItem(index) })
        showSheet(this, PlayerHub.queue.getOrNull(index)?.title, items)
    }

    private fun moveItem(from: Int, to: Int) {
        val c = controller ?: return
        try {
            c.moveMediaItem(from, to)
        } catch (e: Exception) {
            return
        }
        val q = PlayerHub.queue.toMutableList()
        if (from in q.indices && to in q.indices) {
            val t = q.removeAt(from)
            q.add(to, t)
            PlayerHub.queue = q
        }
        PlayerHub.fire()
    }

    private fun removeItem(index: Int) {
        val c = controller ?: return
        try {
            c.removeMediaItem(index)
        } catch (e: Exception) {
            return
        }
        val q = PlayerHub.queue.toMutableList()
        if (index in q.indices) {
            q.removeAt(index)
            PlayerHub.queue = q
        }
        PlayerHub.fire()
        toast("اتشال من الطابور")
    }

    fun toggleLikeCurrent() {
        val t = currentTrack()
        if (t == null) {
            toast("مفيش مقطع شغال")
            return
        }
        toggleLike(t)
    }

    fun toggleLike(t: Track) {
        if (!Auth.isSignedIn()) {
            signIn()
            return
        }
        val on = !Likes.contains(t.id)
        Likes.mark(t.id, on)
        PlayerHub.fire()
        Thread {
            val ok = try {
                Net.like(t.id, on)
                true
            } catch (e: Exception) {
                false
            }
            runOnUiThread {
                if (!ok) {
                    Likes.mark(t.id, !on)
                    PlayerHub.fire()
                    toast("مش قادر أغيّر الإعجاب، جرب تاني")
                } else {
                    toast(if (on) "اتضاف للإعجابات" else "اتشال من الإعجابات")
                }
            }
        }.start()
    }

    private fun copyLink(t: Track) {
        val url = t.permalink ?: ""
        if (url.isEmpty()) {
            toast("مفيش رابط للمقطع")
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("رابط", url))
        toast("اتنسخ الرابط")
    }

    private fun shareLink(t: Track) {
        val url = t.permalink ?: ""
        if (url.isEmpty()) {
            toast("مفيش رابط للمقطع")
            return
        }
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, "${t.title} - ${t.artist}\n$url")
        try {
            startActivity(Intent.createChooser(i, "شارك المقطع"))
        } catch (e: Exception) {
            toast("مش قادر أشارك")
        }
    }

    fun openUser(id: Long, name: String) {
        if (id <= 0) {
            toast("مفيش صفحة للفنان ده")
            return
        }
        push(ProfileScreen(this, id, name).view)
    }

    fun openLink(raw: String) {
        val url = raw.trim()
        if (!url.startsWith("http")) {
            toast("الرابط مش مفهوم")
            return
        }
        toast("بفتح الرابط...")
        Thread {
            try {
                val j = Net.json("/resolve?url=" + URLEncoder.encode(url, "UTF-8"))
                val kind = j.optString("kind", "")
                runOnUiThread {
                    when (kind) {
                        "track" -> {
                            val t = Parse.track(j)
                            if (t == null) toast("مش قادر أفتح المقطع") else playQueue(listOf(t), t.id)
                        }
                        "playlist" -> {
                            val p = Parse.playlist(j)
                            if (p == null) toast("مش قادر أفتح القائمة")
                            else push(PlaylistScreen(this, p.id, p.title).view)
                        }
                        "user" -> {
                            val u = Parse.user(j)
                            if (u == null) toast("مش قادر أفتح الفنان")
                            else push(ProfileScreen(this, u.id, u.username).view)
                        }
                        else -> toast("الرابط مش مدعوم")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("مش قادر أفتح الرابط") }
            }
        }.start()
    }

    fun speedDialog() {
        val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val names = listOf("0.5×", "0.75×", "1.0× عادي", "1.25×", "1.5×", "1.75×", "2.0×")
        showChoice(this, "سرعة التشغيل", names) { i ->
            val c = controller ?: return@showChoice
            c.playbackParameters = PlaybackParameters(speeds[i], c.playbackParameters.pitch)
            applyParams()
            PlayerHub.fire()
        }
    }

    fun sleepDialog() {
        val opts = listOf("15 دقيقة", "30 دقيقة", "45 دقيقة", "60 دقيقة", "إلغاء المؤقت")
        showChoice(this, "مؤقت النوم", opts) { i ->
            sleepTask?.let { handler.removeCallbacks(it) }
        handler.removeCallbacks(loopTicker)
            sleepTask = null
            if (i == 4) {
                toast("اتلغى المؤقت")
                return@showChoice
            }
            val minutes = listOf(15, 30, 45, 60)[i]
            val r = Runnable {
                controller?.pause()
                toast("وقف التشغيل بعد $minutes دقيقة")
            }
            sleepTask = r
            handler.postDelayed(r, minutes * 60_000L)
            toast("هيقف بعد $minutes دقيقة")
        }
    }

    // ---------- account ----------

    fun signIn() {
        val busy = Busy(this, "بفتح صفحة ساوند كلاود...")
        busy.show()
        var cancelled = false
        busy.dialog.setOnCancelListener { cancelled = true }
        Thread {
            try {
                val start = Auth.startLogin()
                var opened = false
                val latch = CountDownLatch(1)
                runOnUiThread {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(start.url)))
                        opened = true
                    } catch (e: Exception) {
                        opened = false
                    }
                    busy.setText("كمّل الدخول في المتصفح واضغط Allow وبعدها ارجع للتطبيق")
                    latch.countDown()
                }
                latch.await(5, TimeUnit.SECONDS)
                if (!opened) throw java.io.IOException("مفيش متصفح على الجهاز")
                val deadline = System.currentTimeMillis() + 180_000L
                while (System.currentTimeMillis() < deadline) {
                    Thread.sleep(1500)
                    if (cancelled) return@Thread
                    val sid = Auth.poll(start.id) ?: continue
                    Auth.setSession(sid)
                    Auth.restoreProfile()
                    if (Auth.me == null) {
                        Auth.setSession(null)
                        throw java.io.IOException("مش قادر أجيب بيانات الحساب")
                    }
                    Likes.load()
                    runOnUiThread {
                        busy.dismiss()
                        toast("أهلاً " + (Auth.me?.username ?: ""))
                        onAuthChanged()
                    }
                    return@Thread
                }
                throw java.io.IOException("الدخول أخد وقت أطول من المسموح")
            } catch (e: Exception) {
                runOnUiThread {
                    busy.dismiss()
                    val m = e.message
                    toast(if (m.isNullOrEmpty()) "فشل تسجيل الدخول" else m)
                }
            }
        }.start()
    }

    fun tokenDialog() {
        showInput(
            this,
            "تسجيل الدخول بتوكن ساوند كلاود",
            "الصق oauth_token من ساوند كلاود",
            { token -> tokenLogin(token) }
        )
    }

    private fun tokenLogin(raw: String) {
        var value = raw.trim()
        if (value.startsWith("OAuth ")) value = value.removePrefix("OAuth ").trim()
        if (value.contains("oauth_token=")) {
            val m = Regex("oauth_token=([^&;\\s]+)").find(value)
            if (m != null) value = m.groupValues[1]
        }
        val busy = Busy(this, "بتأكد التوكن...")
        busy.show()
        Thread {
            Auth.setToken(value)
            Auth.restoreProfile()
            val me = Auth.me
            if (me == null) {
                Auth.setToken(null)
                runOnUiThread {
                    busy.dismiss()
                    toast("التوكن مش صالح")
                }
                return@Thread
            }
            Likes.load()
            runOnUiThread {
                busy.dismiss()
                toast("أهلاً " + me.username)
                onAuthChanged()
            }
        }.start()
    }

    fun onAuthChanged() {
        for (i in screens.indices) screens[i] = null
        selectTab(currentTab)
        refreshBar()
    }

    private val loopTicker = object : Runnable {
        override fun run() {
            val c = controller
            if (c != null && AbLoop.active && c.isPlaying) {
                if (c.currentPosition >= AbLoop.b) c.seekTo(AbLoop.a)
            }
            handler.postDelayed(this, 300)
        }
    }

    fun applyParams() {
        val c = controller ?: return
        val speed = c.playbackParameters.speed
        val pitch = Math.pow(2.0, Settings.pitch() / 12.0).toFloat()
        c.playbackParameters = PlaybackParameters(speed, pitch)
    }

    fun pitchDialog() {
        val opts = ArrayList<String>()
        for (semi in -12..12) {
            opts.add(if (semi == 0) "0 (عادي)" else if (semi > 0) "+$semi" else "$semi")
        }
        showChoice(this, "النغمة (نصف تون)", opts) { i ->
            Settings.setPitch(i - 12)
            applyParams()
            toast("النغمة: " + (i - 12))
        }
    }

    fun fadeDialog() {
        val opts = listOf("مقفول", "٣ ثواني", "٥ ثواني", "٨ ثواني", "١٢ ثانية")
        val values = listOf(0, 3, 5, 8, 12)
        showChoice(this, "فيد بين المقاطع", opts) { i ->
            Settings.setFadeSec(values[i])
            toast(if (values[i] == 0) "الفيد مقفول" else "الفيد ${values[i]} ثواني")
        }
    }

    fun abDialog() {
        val c = controller
        val items = ArrayList<Pair<String, () -> Unit>>()
        items.add("حدد A من الوضع الحالي" to {
            AbLoop.markA(c?.currentPosition ?: 0L)
            toast("A عند " + fmtTime(AbLoop.a))
        })
        items.add("حدد B من الوضع الحالي" to {
            AbLoop.markB(c?.currentPosition ?: 0L)
            if (AbLoop.active) toast("B عند " + fmtTime(AbLoop.b)) else toast("B لازم يكون بعد A")
        })
        if (AbLoop.active) {
            items.add("شغّل من A" to {
                c?.seekTo(AbLoop.a)
                c?.play()
            })
            items.add("امسح التحديد" to {
                AbLoop.clear()
                toast("اتمسح")
            })
        }
        items.add("الفواصل المحفوظة" to { push(BookmarksScreen(this).view) })
        showSheet(this, if (AbLoop.active) "A-B: ${fmtTime(AbLoop.a)} - ${fmtTime(AbLoop.b)}" else "A-B مفيش تحديد", items)
    }

    fun checkUpdate() {
        toast("بدور على تحديث...")
        Thread {
            val tag = latestRelease()
            runOnUiThread {
                if (tag.isNullOrEmpty()) {
                    toast("مش قادر أتحقق من التحديث")
                    return@runOnUiThread
                }
                val current = "v" + BuildConfig.VERSION_NAME
                if (tag == current) {
                    toast("إنت على آخر نسخة ($tag)")
                } else {
                    showSheet(this, "آخر نسخة: $tag وإنت على $current", listOf("افتح صفحة الإصدار" to {
                        try {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/4nir/Motly/releases/latest")))
                        } catch (e: Exception) {
                            toast("مفيش متصفح")
                        }
                    }))
                }
            }
        }.start()
    }

    private var lastBarArt: String? = null

    fun refreshBar() {
        val c = controller
        val md = c?.currentMediaItem?.mediaMetadata
        barTitle.text = md?.title ?: "مفيش حاجة بتشتغل"
        barArtist.text = md?.artist ?: "دوس على أي مقطع تسمعه"
        barPlay.setImageResource(if (c?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play)
        val t = currentTrack()
        if (t?.artwork != lastBarArt) {
            lastBarArt = t?.artwork
            Art.load(t?.artwork, barArt)
        }
        PlayerHub.fire()
    }

    fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        controller?.let {
            it.removeListener(listener)
            it.release()
        }
        controller = null
        sleepTask?.let { handler.removeCallbacks(it) }
        handler.removeCallbacks(loopTicker)
        super.onDestroy()
    }
}

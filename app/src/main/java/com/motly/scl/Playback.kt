package com.motly.scl

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class ScResolver : ResolvingDataSource.Resolver {
    private val cache = ConcurrentHashMap<String, String>()

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val u = dataSpec.uri.toString()
        if (!u.startsWith(Net.API + "/media/")) return dataSpec
        val resolved = cache[u] ?: Net.resolveStream(u).also { cache[u] = it }
        return dataSpec.withUri(Uri.parse(resolved))
    }
}

class ScMediaSourceFactory(private val ds: DataSource.Factory) : MediaSource.Factory {
    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory = this

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory = this

    override fun getSupportedTypes(): IntArray =
        intArrayOf(C.CONTENT_TYPE_HLS, C.CONTENT_TYPE_OTHER)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val mime = mediaItem.localConfiguration?.mimeType
        return if (mime == MimeTypes.APPLICATION_M3U8) {
            HlsMediaSource.Factory(ds).createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(ds).createMediaSource(mediaItem)
        }
    }
}

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var cache: SimpleCache? = null
    private val handler = Handler(Looper.getMainLooper())
    private var fadeStart = 0L
    private var fadingIn = false

    override fun onCreate() {
        super.onCreate()
        Net.init(this)
        Store.init(this)
        Settings.init(this)
        Auth.init(this)
        Bookmarks.init(this)

        val dir = File(cacheDir, "motly-audio")
        if (Settings.clearCachePending()) {
            try {
                dir.deleteRecursively()
            } catch (ignored: Exception) {
            }
            Settings.setClearCachePending(false)
        }
        val sizeBytes = Settings.cacheMb().toLong() * 1024L * 1024L
        val disk = try {
            SimpleCache(dir, LeastRecentlyUsedCacheEvictor(sizeBytes))
        } catch (e: Exception) {
            null
        }
        cache = disk

        val upstream = DefaultDataSource.Factory(this)
        val base: DataSource.Factory = if (disk != null) {
            CacheDataSource.Factory().setCache(disk).setUpstreamDataSourceFactory(upstream)
        } else {
            upstream
        }
        val source = ResolvingDataSource.Factory(base, ScResolver())
        val attrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(ScMediaSourceFactory(source))
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        try {
            Eq.attach(player.audioSessionId)
        } catch (ignored: Exception) {
        }
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                fadingIn = Settings.fadeSec() > 0
                fadeStart = System.currentTimeMillis()
                if (!fadingIn) player.volume = 1f
            }
        })
        session = MediaSession.Builder(this, player).build()
        handler.post(ticker)
    }

    private val ticker = object : Runnable {
        override fun run() {
            val p = session?.player
            if (p != null) {
                val fadeMs = Settings.fadeSec() * 1000L
                if (fadeMs <= 0L) {
                    p.volume = 1f
                    fadingIn = false
                } else if (fadingIn) {
                    val t = System.currentTimeMillis() - fadeStart
                    p.volume = (t.toFloat() / fadeMs.toFloat()).coerceIn(0.02f, 1f)
                    if (t >= fadeMs) fadingIn = false
                } else if (p.isPlaying) {
                    val dur = p.duration
                    if (dur > 0 && dur < Int.MAX_VALUE) {
                        val rem = dur - p.currentPosition
                        p.volume = if (rem < fadeMs) (rem.toFloat() / fadeMs.toFloat()).coerceIn(0.02f, 1f) else 1f
                    } else {
                        p.volume = 1f
                    }
                }
            }
            handler.postDelayed(this, 250)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        session?.let {
            it.player.release()
            it.release()
        }
        session = null
        Eq.release()
        try {
            cache?.release()
        } catch (ignored: Exception) {
        }
        cache = null
        super.onDestroy()
    }
}

object PlayerHub {
    var queue: List<Track> = emptyList()
    private val listeners = ArrayList<() -> Unit>()

    fun addListener(l: () -> Unit) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    fun fire() {
        for (l in ArrayList(listeners)) l.invoke()
    }
}

package com.motly.scl

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object Art {
    private val cache = object : LruCache<String, Bitmap>(48) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    fun load(url: String?, iv: ImageView) {
        iv.tag = url
        iv.setImageDrawable(null)
        if (url.isNullOrEmpty()) return
        if (Settings.noArtwork()) return
        val src = if (Settings.lightArtwork()) url.replace("-t500x500", "-t200x200") else url
        val hit = cache.get(src)
        if (hit != null) {
            iv.setImageBitmap(hit)
            return
        }
        pool.execute {
            val bmp = try {
                val c = URL(src).openConnection() as HttpURLConnection
                c.connectTimeout = 12000
                c.readTimeout = 15000
                c.setRequestProperty("User-Agent", Net.UA)
                val bytes = c.inputStream.use { it.readBytes() }
                c.disconnect()
                val opts = BitmapFactory.Options()
                opts.inSampleSize = 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } catch (e: Exception) {
                null
            }
            if (bmp != null) {
                cache.put(src, bmp)
                main.post { if (iv.tag == url) iv.setImageBitmap(bmp) }
            }
        }
    }
}

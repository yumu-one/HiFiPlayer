package com.example.hifiplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

object Covers {
    private val cache = LruCache<String, Bitmap>(96)
    private val missing = ConcurrentHashMap.newKeySet<String>()

    suspend fun load(ctx: Context, uri: String, maxPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$uri@$maxPx"
        val hit = cache.get(key)
        if (hit != null) return@withContext hit
        if (missing.contains(uri)) return@withContext null
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, Uri.parse(uri))
            val data = r.embeddedPicture
            if (data == null) {
                missing.add(uri)
                return@withContext null
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            var s = 1
            while (bounds.outWidth / (s * 2) >= maxPx && bounds.outHeight / (s * 2) >= maxPx) s *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = s }
            val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, opts)
            if (bmp != null) cache.put(key, bmp)
            bmp
        } catch (e: Throwable) {
            null
        } finally {
            runCatching { r.release() }
        }
    }
}

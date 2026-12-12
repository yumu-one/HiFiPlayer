package com.example.hifiplayer

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Library {
    private val AUDIO = setOf("flac", "wav", "mp3", "m4a", "aac", "ogg", "opus")

    private class Child(val id: String, val name: String, val mime: String?, val size: Long, val modified: Long)

    private fun cacheFile(ctx: Context) = File(ctx.filesDir, "library.json")

    fun loadCache(ctx: Context): List<Track> = runCatching {
        val arr = JSONArray(cacheFile(ctx).readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Track(
                o.getString("u"), o.getString("t"), o.getString("a"), o.getString("b"),
                o.getLong("d"), o.getLong("s"), o.getLong("m"), o.getString("e"),
                o.getString("l").ifEmpty { null }, o.getInt("r"), o.getInt("p")
            )
        }
    }.getOrDefault(emptyList())

    fun saveCache(ctx: Context, list: List<Track>) {
        val arr = JSONArray()
        for (t in list) {
            val o = JSONObject()
            o.put("u", t.uri); o.put("t", t.title); o.put("a", t.artist); o.put("b", t.album)
            o.put("d", t.durationMs); o.put("s", t.size); o.put("m", t.modified); o.put("e", t.ext)
            o.put("l", t.lrcUri ?: ""); o.put("r", t.sampleRate); o.put("p", t.bits)
            arr.put(o)
        }
        runCatching { cacheFile(ctx).writeText(arr.toString()) }
    }

    private fun children(ctx: Context, tree: Uri, parentId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val proj = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val out = ArrayList<Child>()
        ctx.contentResolver.query(uri, proj, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                out.add(Child(c.getString(0), c.getString(1) ?: "", c.getString(2), c.getLong(3), c.getLong(4)))
            }
        }
        return out
    }

    fun scan(ctx: Context, tree: Uri, cache: Map<String, Track>): List<Track> {
        val out = ArrayList<Track>()
        fun walk(docId: String) {
            val kids = children(ctx, tree, docId)
            val lrcs = kids
                .filter { it.name.endsWith(".lrc", ignoreCase = true) }
                .associateBy { it.name.substringBeforeLast('.').lowercase() }
            for (k in kids) {
                if (k.mime == DocumentsContract.Document.MIME_TYPE_DIR) { walk(k.id); continue }
                val ext = k.name.substringAfterLast('.', "").lowercase()
                if (ext !in AUDIO) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, k.id).toString()
                val base = k.name.substringBeforeLast('.')
                val lrc = lrcs[base.lowercase()]?.let {
                    DocumentsContract.buildDocumentUriUsingTree(tree, it.id).toString()
                }
                val c = cache[uri]
                if (c != null && c.size == k.size && c.modified == k.modified) {
                    out.add(c.copy(lrcUri = lrc))
                } else {
                    out.add(readMeta(ctx, uri, base, ext, k.size, k.modified, lrc))
                }
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree))
        return out
    }

    private fun readMeta(
        ctx: Context, uri: String, base: String, ext: String,
        size: Long, modified: Long, lrc: String?
    ): Track {
        var title = base
        var artist = ""
        var album = ""
        var dur = 0L
        var sr = 0
        var bits = 0
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, Uri.parse(uri))
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it }
            artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST) ?: ""
            album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: ""
            dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (Build.VERSION.SDK_INT >= 31) {
                sr = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
                bits = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0
            }
        } catch (e: Throwable) {
            // 读不到标签就用文件名
        } finally {
            runCatching { r.release() }
        }
        return Track(uri, title, artist, album, dur, size, modified, ext, lrc, sr, bits)
    }
}

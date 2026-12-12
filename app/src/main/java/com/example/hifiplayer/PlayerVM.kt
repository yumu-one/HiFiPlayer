package com.example.hifiplayer

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerVM(app: Application) : AndroidViewModel(app) {
    private val ctx: Application = app
    private val prefs = app.getSharedPreferences("hifi", 0)
    private var controller: MediaController? = null
    private var lyricsFor: String? = null

    val tracks = MutableStateFlow<List<Track>>(emptyList())
    val queue = MutableStateFlow<List<Track>>(emptyList())
    val current = MutableStateFlow<Track?>(null)
    val isPlaying = MutableStateFlow(false)
    val positionMs = MutableStateFlow(0L)
    val durationMs = MutableStateFlow(0L)
    val channels = MutableStateFlow(2)
    val favorites = MutableStateFlow<Set<String>>(emptySet())
    val lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val scanning = MutableStateFlow(false)
    val background = MutableStateFlow<Bitmap?>(null)
    val rootUri = MutableStateFlow<String?>(null)
    val sortKey = MutableStateFlow(SortKey.SIZE)
    val sortDesc = MutableStateFlow(true)

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this@PlayerVM.isPlaying.value = isPlaying
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrent()
        }

        override fun onTracksChanged(tracks: Tracks) {
            val g = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected } ?: return
            if (g.length > 0) {
                val n = g.getTrackFormat(0).channelCount
                channels.value = if (n > 0) n else 2
            }
        }
    }

    init {
        favorites.value = (prefs.getStringSet("favs", emptySet()) ?: emptySet()).toSet()
        rootUri.value = prefs.getString("root", null)
        prefs.getString("bg", null)?.let { loadBg(Uri.parse(it)) }
        connect()
        poll()
        viewModelScope.launch(Dispatchers.IO) {
            tracks.value = Library.loadCache(ctx)
            withContext(Dispatchers.Main) { restoreQueue() }
            rescanInternal()
            withContext(Dispatchers.Main) { restoreQueue() }
        }
    }

    private fun connect() {
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val f = MediaController.Builder(ctx, token).buildAsync()
        f.addListener({
            runCatching { f.get() }.onSuccess { c ->
                controller = c
                c.addListener(listener)
                isPlaying.value = c.isPlaying
                restoreQueue()
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun poll() {
        viewModelScope.launch {
            while (isActive) {
                controller?.let { c ->
                    positionMs.value = c.currentPosition.coerceAtLeast(0L)
                    val d = c.duration
                    if (d > 0 && d != C.TIME_UNSET) durationMs.value = d
                }
                delay(250)
            }
        }
    }

    private fun restoreQueue() {
        val c = controller ?: return
        if (queue.value.isEmpty() && c.mediaItemCount > 0) {
            val map = tracks.value.associateBy { it.uri }
            val q = (0 until c.mediaItemCount).mapNotNull { map[c.getMediaItemAt(it).mediaId] }
            if (q.size == c.mediaItemCount) queue.value = q
        }
        syncCurrent()
    }

    private fun syncCurrent() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId
        val t = queue.value.firstOrNull { it.uri == id }
        current.value = t
        if (t != null) {
            durationMs.value = t.durationMs
            loadLyrics(t)
        }
    }

    private fun loadLyrics(t: Track) {
        if (lyricsFor == t.uri) return
        lyricsFor = t.uri
        lyrics.value = emptyList()
        val u = t.lrcUri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val lines = runCatching {
                ctx.contentResolver.openInputStream(Uri.parse(u))!!.use { Lrc.parse(Lrc.decode(it.readBytes())) }
            }.getOrDefault(emptyList())
            if (lyricsFor == t.uri) lyrics.value = lines
        }
    }

    // ---------- 曲库 ----------
    private suspend fun rescanInternal() {
        val root = prefs.getString("root", null) ?: return
        scanning.value = true
        try {
            val list = Library.scan(ctx, Uri.parse(root), tracks.value.associateBy { it.uri })
            tracks.value = list
            Library.saveCache(ctx, list)
        } catch (e: Throwable) {
            // 扫描失败时保留旧列表
        } finally {
            scanning.value = false
        }
    }

    fun rescan() {
        viewModelScope.launch(Dispatchers.IO) {
            rescanInternal()
            withContext(Dispatchers.Main) { restoreQueue() }
        }
    }

    fun setFolder(uri: Uri) {
        prefs.edit().putString("root", uri.toString()).apply()
        rootUri.value = uri.toString()
        rescan()
    }

    // ---------- 背景 ----------
    private fun loadBg(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
                var s = 1
                while (bounds.outWidth / (s * 2) >= 1440) s *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = s }
                ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
            background.value = bmp
        }
    }

    fun setBackground(uri: Uri) {
        prefs.edit().putString("bg", uri.toString()).apply()
        loadBg(uri)
    }

    fun clearBackground() {
        prefs.edit().remove("bg").apply()
        background.value = null
    }

    // ---------- 收藏 ----------
    fun toggleFav(uri: String) {
        val s = favorites.value.toMutableSet()
        if (!s.add(uri)) s.remove(uri)
        favorites.value = s
        prefs.edit().putStringSet("favs", s).apply()
    }

    // ---------- 播放控制 ----------
    private fun toItem(t: Track): MediaItem =
        MediaItem.Builder()
            .setMediaId(t.uri)
            .setUri(t.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(t.title)
                    .setArtist(t.artist)
                    .setAlbumTitle(t.album)
                    .build()
            )
            .build()

    fun playList(list: List<Track>, index: Int, shuffle: Boolean = false) {
        val c = controller ?: return
        if (list.isEmpty()) return
        queue.value = list
        c.setMediaItems(list.map { toItem(it) }, index.coerceIn(0, list.size - 1), 0L)
        c.shuffleModeEnabled = shuffle
        c.repeatMode = Player.REPEAT_MODE_ALL
        c.prepare()
        c.play()
        syncCurrent()
    }

    fun playTrack(list: List<Track>, t: Track) {
        playList(list, list.indexOfFirst { it.uri == t.uri }.coerceAtLeast(0))
    }

    fun shuffleAll(list: List<Track>) {
        if (list.isEmpty()) return
        playList(list, list.indices.random(), shuffle = true)
    }

    fun playIndex(i: Int) {
        controller?.let { it.seekTo(i, 0L); it.play() }
    }

    fun playNext(t: Track) {
        val c = controller
        if (c == null || c.mediaItemCount == 0) {
            playList(listOf(t), 0)
            return
        }
        val at = c.currentMediaItemIndex + 1
        c.addMediaItem(at, toItem(t))
        val q = queue.value.toMutableList()
        q.add(at.coerceAtMost(q.size), t)
        queue.value = q
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() { controller?.seekToNextMediaItem() }
    fun prev() { controller?.seekToPreviousMediaItem() }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }

    fun seekFraction(f: Float) {
        val d = durationMs.value
        if (d > 0) controller?.seekTo((f * d).toLong())
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}

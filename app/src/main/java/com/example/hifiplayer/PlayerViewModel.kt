package com.example.hifiplayer

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hifiplayer.audio.PlayerEngine
import com.example.hifiplayer.library.Library
import com.example.hifiplayer.library.Track
import com.example.hifiplayer.lyrics.LrcParser
import com.example.hifiplayer.lyrics.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    val engine = PlayerEngine(app)
    val tracks = MutableStateFlow<List<Track>>(emptyList())
    val lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val index = MutableStateFlow(-1)
    private val prefs = app.getSharedPreferences("hifi", 0)

    init {
        engine.onCompleted = { next() }
        prefs.getString("root", null)?.let { loadFolder(Uri.parse(it), persist = false) }
    }

    fun loadFolder(uri: Uri, persist: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            val root = DocumentFile.fromTreeUri(getApplication(), uri) ?: return@launch
            tracks.value = Library.scan(root)
            if (persist) prefs.edit().putString("root", uri.toString()).apply()
        }
    }

    fun play(i: Int) {
        val t = tracks.value.getOrNull(i) ?: return
        index.value = i
        lyrics.value = emptyList()
        engine.play(t)
        viewModelScope.launch(Dispatchers.IO) {
            lyrics.value = t.lrcUri?.let { u ->
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(u)!!.use {
                        LrcParser.parse(it.readBytes().toString(Charsets.UTF_8))
                    }
                }.getOrNull()
            } ?: emptyList()
        }
    }

    fun next() { val n = tracks.value.size; if (n > 0) play((index.value + 1) % n) }
    fun prev() { val n = tracks.value.size; if (n > 0) play((index.value - 1 + n) % n) }

    override fun onCleared() { engine.stop() }
}

package com.example.hifiplayer.library

import android.net.Uri
import androidx.documentfile.provider.DocumentFile

data class Track(val uri: Uri, val title: String, val lrcUri: Uri?)

object Library {
    private val AUDIO_EXT = setOf("flac", "wav", "mp3", "m4a", "aac", "ogg", "opus")

    /** 递归扫描文件夹;同目录下同名 .lrc 自动关联为歌词。 */
    fun scan(root: DocumentFile): List<Track> {
        val out = mutableListOf<Track>()
        fun walk(dir: DocumentFile) {
            val files = dir.listFiles()
            val lrcs = files
                .filter { it.name?.endsWith(".lrc", ignoreCase = true) == true }
                .associateBy { it.name!!.substringBeforeLast('.').lowercase() }
            for (f in files) {
                if (f.isDirectory) { walk(f); continue }
                val name = f.name ?: continue
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in AUDIO_EXT) continue
                val base = name.substringBeforeLast('.')
                out += Track(f.uri, base, lrcs[base.lowercase()]?.uri)
            }
        }
        walk(root)
        return out.sortedBy { it.title.lowercase() }
    }
}

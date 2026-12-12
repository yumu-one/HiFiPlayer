package com.example.hifiplayer

data class Track(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val size: Long,
    val modified: Long,
    val ext: String,
    val lrcUri: String?,
    val sampleRate: Int,
    val bits: Int
) {
    val lossless: Boolean get() = ext in LOSSLESS

    companion object {
        private val LOSSLESS = setOf("flac", "wav", "alac", "aiff", "aif", "ape")
    }
}

enum class SortKey(val label: String) {
    TITLE("标题"), ARTIST("艺术家"), DURATION("时长"), SIZE("文件大小"), ADDED("修改时间")
}

fun sortTracks(list: List<Track>, key: SortKey, desc: Boolean): List<Track> {
    val cmp: Comparator<Track> = when (key) {
        SortKey.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { t: Track -> t.title }
        SortKey.ARTIST -> compareBy(String.CASE_INSENSITIVE_ORDER) { t: Track -> t.artist }
        SortKey.DURATION -> compareBy<Track> { it.durationMs }
        SortKey.SIZE -> compareBy<Track> { it.size }
        SortKey.ADDED -> compareBy<Track> { it.modified }
    }
    return if (desc) list.sortedWith(cmp.reversed()) else list.sortedWith(cmp)
}

fun fmtTime(ms: Long): String {
    val s = ms.coerceAtLeast(0L) / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

fun formatChip(t: Track?, ch: Int): String {
    if (t == null) return ""
    val p = mutableListOf(t.ext)
    if (t.sampleRate > 0) {
        p.add(if (t.sampleRate % 1000 == 0) "${t.sampleRate / 1000}kHz" else "${"%.1f".format(t.sampleRate / 1000.0)}kHz")
    }
    if (t.bits > 0) p.add("${t.bits}bits")
    p.add("${ch}ch")
    return p.joinToString(" / ")
}

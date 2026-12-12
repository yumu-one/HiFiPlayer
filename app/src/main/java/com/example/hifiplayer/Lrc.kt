package com.example.hifiplayer

data class LyricLine(val timeMs: Long, val text: String, val trans: String?)

object Lrc {
    private val TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    fun decode(bytes: ByteArray): String {
        val s = bytes.toString(Charsets.UTF_8)
        if (!s.contains('\uFFFD')) return s
        return runCatching { String(bytes, charset("GBK")) }.getOrDefault(s)
    }

    fun parse(raw: String): List<LyricLine> {
        val tmp = mutableListOf<Pair<Long, String>>()
        for (line in raw.removePrefix("\uFEFF").lines()) {
            val tags = TAG.findAll(line).toList()
            if (tags.isEmpty()) continue
            val text = line.substring(tags.last().range.last + 1).trim()
            for (m in tags) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) {
                    0 -> 0
                    1 -> frac.toInt() * 100
                    2 -> frac.toInt() * 10
                    else -> frac.take(3).toInt()
                }
                tmp.add(Pair((min * 60 + sec) * 1000 + ms, text))
            }
        }
        tmp.sortBy { it.first }
        val out = mutableListOf<LyricLine>()
        for ((t, s) in tmp) {
            val last = out.lastOrNull()
            if (last != null && last.timeMs == t && last.trans == null && s.isNotBlank()) {
                out[out.size - 1] = last.copy(trans = s)
            } else {
                out.add(LyricLine(t, s, null))
            }
        }
        return out.filter { it.text.isNotBlank() || it.trans != null }
    }

    fun indexAt(lines: List<LyricLine>, posMs: Long): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= posMs) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
}

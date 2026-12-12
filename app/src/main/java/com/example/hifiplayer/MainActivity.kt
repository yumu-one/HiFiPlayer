package com.example.hifiplayer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hifiplayer.lyrics.LrcParser
import com.example.hifiplayer.lyrics.LyricLine

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface(Modifier.fillMaxSize()) { App() } } }
    }
}

private fun fmt(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

@Composable
fun App(vm: PlayerViewModel = viewModel()) {
    val ctx = LocalContext.current
    val tracks by vm.tracks.collectAsState()
    val lyrics by vm.lyrics.collectAsState()
    val st by vm.engine.state.collectAsState()
    var showLib by remember { mutableStateOf(true) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            vm.loadFolder(it)
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { picker.launch(null) }) { Text("选择音乐文件夹") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showLib = !showLib }) { Text(if (showLib) "正在播放" else "曲库(${tracks.size})") }
        }
        Spacer(Modifier.height(8.dp))
        if (showLib) {
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(tracks) { i, t ->
                    Text(
                        t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { vm.play(i); showLib = false }
                            .padding(vertical = 12.dp)
                    )
                }
            }
        } else {
            Text(st.title.ifEmpty { "未播放" }, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(st.info, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            LyricsView(lyrics, st.positionMs, Modifier.weight(1f).fillMaxWidth())
            var drag by remember { mutableStateOf<Float?>(null) }
            Slider(
                value = drag ?: st.positionMs.toFloat(),
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { vm.engine.seek(it.toLong()) }; drag = null },
                valueRange = 0f..maxOf(1f, st.durationMs.toFloat())
            )
            Row(Modifier.fillMaxWidth()) {
                Text(fmt((drag ?: st.positionMs.toFloat()).toLong()), fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text(fmt(st.durationMs), fontSize = 12.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { vm.prev() }) { Text("⏮", fontSize = 28.sp) }
                TextButton(onClick = { vm.engine.togglePause() }) { Text(if (st.playing) "⏸" else "▶", fontSize = 28.sp) }
                TextButton(onClick = { vm.next() }) { Text("⏭", fontSize = 28.sp) }
            }
        }
    }
}

@Composable
fun LyricsView(lines: List<LyricLine>, posMs: Long, modifier: Modifier = Modifier) {
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("无歌词(把同名 .lrc 放在歌曲旁边)", color = MaterialTheme.colorScheme.outline) }
        return
    }
    val cur = LrcParser.indexAt(lines, posMs)
    val state = rememberLazyListState()
    LaunchedEffect(cur) { if (cur >= 0) state.animateScrollToItem(maxOf(0, cur - 3)) }
    LazyColumn(modifier, state = state, horizontalAlignment = Alignment.CenterHorizontally) {
        itemsIndexed(lines) { i, l ->
            val on = i == cur
            Text(
                l.text.ifEmpty { "♪" }, textAlign = TextAlign.Center,
                fontSize = if (on) 22.sp else 16.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
        }
    }
}

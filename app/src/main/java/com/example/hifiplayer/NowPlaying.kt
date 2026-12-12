package com.example.hifiplayer

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

@Composable
fun LyricsView(lines: List<LyricLine>, posMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "暂无歌词\n把同名 .lrc 放在歌曲旁边", color = Color.White.copy(alpha = 0.6f),
                textAlign = TextAlign.Center, fontSize = 16.sp
            )
        }
        return
    }
    val cur = Lrc.indexAt(lines, posMs)
    val state = rememberLazyListState()
    val offsetPx = with(LocalDensity.current) { -90.dp.roundToPx() }
    LaunchedEffect(cur) {
        if (cur >= 0) state.animateScrollToItem(cur, offsetPx)
    }
    LazyColumn(
        modifier, state = state,
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 240.dp)
    ) {
        itemsIndexed(lines) { i, l ->
            val a by animateFloatAsState(if (i == cur) 1f else 0.38f, label = "lyricAlpha")
            Column(
                Modifier.fillMaxWidth()
                    .clickable { onSeek(l.timeMs) }
                    .padding(vertical = 12.dp)
                    .alpha(a)
            ) {
                Text(l.text, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
                if (l.trans != null) {
                    Text(
                        l.trans, color = Color.White.copy(alpha = 0.85f), fontSize = 19.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NowPlaying(vm: PlayerVM, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val t by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val pos by vm.positionMs.collectAsState()
    val dur by vm.durationMs.collectAsState()
    val ch by vm.channels.collectAsState()
    val favs by vm.favorites.collectAsState()
    val lyrics by vm.lyrics.collectAsState()
    val queue by vm.queue.collectAsState()
    var lyricMode by rememberSaveable { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val track = t
    val accent = rememberAccent(track?.uri)
    val isFav = track != null && track.uri in favs

    BackHandler { if (showQueue) showQueue = false else onClose() }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF121216))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Cover(track?.uri, 256, Modifier.fillMaxSize().blur(70.dp), RectangleShape)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(accent.copy(alpha = 0.6f), Color.Black.copy(alpha = 0.85f)))
            )
        )

        Column(Modifier.fillMaxSize()) {
            if (!lyricMode) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    Cover(track?.uri, 1024, Modifier.fillMaxSize(), RectangleShape)
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(140.dp).background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))
                        )
                    )
                    IconButton(onClick = onClose, modifier = Modifier.statusBarsPadding().padding(6.dp)) {
                        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            track?.title ?: "", color = Color.White, fontSize = 30.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            track?.artist ?: "", color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    RoundIcon(if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder, isFav) {
                        track?.let { vm.toggleFav(it.uri) }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box {
                        RoundIcon(Icons.Filled.MoreVert, false) { menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (isFav) "取消收藏" else "收藏") },
                                onClick = { menu = false; track?.let { vm.toggleFav(it.uri) } }
                            )
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Cover(track?.uri, 192, Modifier.size(68.dp), RoundedCornerShape(14.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track?.title ?: "", color = Color.White, fontSize = 24.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            track?.artist ?: "", color = Color.White.copy(alpha = 0.7f), fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    RoundIcon(if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder, isFav) {
                        track?.let { vm.toggleFav(it.uri) }
                    }
                }
                LyricsView(lyrics, pos, { vm.seekTo(it) }, Modifier.weight(1f).fillMaxWidth())
            }

            Column(Modifier.padding(horizontal = 22.dp).padding(top = 14.dp)) {
                SeekBar(
                    progress = if (dur > 0) pos.toFloat() / dur.toFloat() else 0f,
                    onSeek = { vm.seekFraction(it) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(fmtTime(pos), color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        formatChip(track, ch), color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    Text(fmtTime(dur), color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.prev() }, modifier = Modifier.size(72.dp)) {
                    Icon(Icons.Filled.FastRewind, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(52.dp))
                }
                IconButton(onClick = { vm.togglePlay() }, modifier = Modifier.size(96.dp)) {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null,
                        tint = Color.White.copy(alpha = 0.95f), modifier = Modifier.size(84.dp)
                    )
                }
                IconButton(onClick = { vm.next() }, modifier = Modifier.size(72.dp)) {
                    Icon(Icons.Filled.FastForward, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(52.dp))
                }
            }

            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 40.dp, end = 40.dp, bottom = 22.dp, top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIcon(Icons.Filled.FormatQuote, lyricMode, flat = true) { lyricMode = !lyricMode }
                RoundIcon(Icons.Filled.Cast, false, flat = true) {
                    runCatching { ctx.startActivity(Intent(Settings.Panel.ACTION_VOLUME)) }
                }
                RoundIcon(Icons.AutoMirrored.Filled.QueueMusic, false, flat = true) { showQueue = true }
            }
        }

        if (showQueue) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                    .clickable { showQueue = false }
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.62f)
                    .background(Color(0xFF1E1E24), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .navigationBarsPadding()
            ) {
                Text(
                    "播放队列 · ${queue.size} 首", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(20.dp)
                )
                val ls = rememberLazyListState()
                val curIdx = queue.indexOfFirst { it.uri == track?.uri }
                LaunchedEffect(showQueue) { if (curIdx > 0) ls.scrollToItem(max(0, curIdx - 2)) }
                LazyColumn(Modifier.fillMaxSize(), state = ls) {
                    itemsIndexed(queue) { i, q ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.playIndex(i) }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Cover(q.uri, 128, Modifier.size(46.dp), RoundedCornerShape(10.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    q.title, color = if (i == curIdx) Accent else Color.White, fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    q.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    flat: Boolean = false,
    onClick: () -> Unit
) {
    val bg = if (active) Color(0xFFF1E8E4) else Color.White.copy(alpha = 0.18f)
    val fg = if (active) Color(0xFF2B2623) else Color.White.copy(alpha = 0.92f)
    val shape = if (flat) RoundedCornerShape(16.dp) else CircleShape
    Box(
        Modifier.size(if (flat) 56.dp else 46.dp).background(bg, shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(if (flat) 30.dp else 24.dp))
    }
}

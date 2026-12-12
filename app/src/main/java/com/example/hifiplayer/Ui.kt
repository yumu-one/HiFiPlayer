package com.example.hifiplayer

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Accent = Color(0xFFF5A55A)
val Ink = Color(0xFFF3E7E0)
val PillColor = Color(0xB3505055)

@Composable
fun HifiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.Black,
            surface = Color(0xFF1B1B20),
            onSurface = Ink,
            background = Color(0xFF121216)
        ),
        content = content
    )
}

@Composable
fun Cover(
    uri: String?,
    sizePx: Int,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    val ctx = LocalContext.current.applicationContext
    val bmp by produceState<Bitmap?>(null, uri, sizePx) {
        value = null
        value = if (uri == null) null else Covers.load(ctx, uri, sizePx)
    }
    Box(
        modifier.clip(shape).background(Color(0xFF3A3A44)),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Filled.MusicNote, null, tint = Color.White.copy(alpha = 0.4f))
        }
    }
}

@Composable
fun rememberAccent(uri: String?): Color {
    val ctx = LocalContext.current.applicationContext
    val c by produceState(Color(0xFF3A2E2A), uri) {
        if (uri != null) {
            val b = Covers.load(ctx, uri, 96)
            if (b != null) {
                val p = withContext(Dispatchers.Default) { Palette.from(b).generate() }
                val d = p.getDarkMutedColor(p.getDominantColor(0xFF3A2E2A.toInt()))
                value = Color(d)
            }
        }
    }
    return c
}

@Composable
fun AppBackground(vm: PlayerVM) {
    val bg by vm.background.collectAsState()
    Box(Modifier.fillMaxSize()) {
        val b = bg
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFFC1553A), Color(0xFF7A3B34), Color(0xFF241A1C)))
                )
            )
        }
    }
}

@Composable
fun TrackRow(
    t: Track,
    current: Boolean,
    fav: Boolean,
    onClick: () -> Unit,
    onNext: () -> Unit,
    onFav: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val sub = listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(t.uri, 160, Modifier.size(56.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.title, color = if (current) Accent else Ink, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (t.lossless) {
                    Text(
                        "MQ", fontSize = 11.sp, color = Accent, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Accent.copy(alpha = 0.22f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    sub, color = Ink.copy(alpha = 0.75f), fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (fav) {
            Icon(Icons.Filled.Favorite, null, tint = Color(0xFFFF5C7A), modifier = Modifier.size(18.dp))
        }
        Text(
            fmtTime(t.durationMs), color = Ink.copy(alpha = 0.8f), fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null, tint = Ink) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("下一首播放") }, onClick = { menu = false; onNext() })
                DropdownMenuItem(
                    text = { Text(if (fav) "取消收藏" else "收藏") },
                    onClick = { menu = false; onFav() }
                )
            }
        }
    }
}

@Composable
fun SeekBar(progress: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableStateOf(1) }
    val seek by rememberUpdatedState(onSeek)
    Box(
        modifier
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { off -> seek((off.x / widthPx).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { off -> dragging = (off.x / widthPx).coerceIn(0f, 1f) },
                    onHorizontalDrag = { change, _ -> dragging = (change.position.x / widthPx).coerceIn(0f, 1f) },
                    onDragEnd = { dragging?.let { seek(it) }; dragging = null },
                    onDragCancel = { dragging = null }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val p = (dragging ?: progress).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f)))
        Box(Modifier.fillMaxWidth(p).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
    }
}

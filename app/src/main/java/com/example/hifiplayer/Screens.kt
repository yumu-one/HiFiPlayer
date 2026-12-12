package com.example.hifiplayer

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp)
    )
}

@Composable
fun EmptyHint(msg: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(msg, color = Ink.copy(alpha = 0.8f), fontSize = 16.sp, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
            ) { Text(action) }
        }
    }
}

@Composable
fun LibraryScreen(vm: PlayerVM, bottomPad: Dp, onSearch: () -> Unit, onSettings: () -> Unit) {
    val tracks by vm.tracks.collectAsState()
    val key by vm.sortKey.collectAsState()
    val desc by vm.sortDesc.collectAsState()
    val favs by vm.favorites.collectAsState()
    val cur by vm.current.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val sorted = remember(tracks, key, desc) { sortTracks(tracks, key, desc) }
    var sortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("音乐库", Modifier.weight(1f))
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, null, tint = Ink) }
            Box {
                IconButton(onClick = { sortMenu = true }) {
                    Icon(Icons.AutoMirrored.Filled.Sort, null, tint = Ink)
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    for (k in SortKey.values()) {
                        DropdownMenuItem(
                            text = { Text(k.label) },
                            trailingIcon = { if (k == key) Icon(Icons.Filled.Check, null) },
                            onClick = { vm.sortKey.value = k; sortMenu = false }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (desc) "切换为升序" else "切换为降序") },
                        onClick = { vm.sortDesc.value = !desc; sortMenu = false }
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Shuffle, null, tint = Accent,
                modifier = Modifier.size(26.dp).clickable { vm.shuffleAll(sorted) }
            )
            Spacer(Modifier.width(14.dp))
            Text(
                "${sorted.size} 首歌曲 · ${key.label} · ${if (desc) "降序" else "升序"}",
                color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
            )
            if (scanning) CircularProgressIndicator(Modifier.size(20.dp), color = Accent, strokeWidth = 2.dp)
        }
        if (sorted.isEmpty()) {
            EmptyHint(
                if (scanning) "正在扫描…" else "还没有歌曲\n先去设置里选择音乐文件夹",
                if (scanning) null else "打开设置", onSettings
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad)) {
                items(sorted, key = { it.uri }) { t ->
                    TrackRow(
                        t, cur?.uri == t.uri, t.uri in favs,
                        onClick = { vm.playTrack(sorted, t) },
                        onNext = { vm.playNext(t) },
                        onFav = { vm.toggleFav(t.uri) }
                    )
                }
            }
        }
    }
}

@Composable
fun HomeScreen(vm: PlayerVM, bottomPad: Dp) {
    val tracks by vm.tracks.collectAsState()
    val favs by vm.favorites.collectAsState()
    val recent = remember(tracks) { tracks.sortedByDescending { it.modified }.take(12) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPad)) {
        ScreenTitle("首页")
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { vm.shuffleAll(tracks) },
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
            ) {
                Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp)); Text("随机播放")
            }
            OutlinedButton(onClick = { vm.playList(tracks, 0) }) {
                Icon(Icons.Filled.PlayArrow, null, tint = Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp)); Text("顺序播放", color = Ink)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "共 ${tracks.size} 首 · 收藏 ${favs.size} 首", color = Ink.copy(alpha = 0.8f),
            fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
        if (recent.isNotEmpty()) {
            Text(
                "最近添加", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp)
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(recent, key = { it.uri }) { t ->
                    Column(Modifier.width(132.dp).clickable { vm.playTrack(tracks, t) }) {
                        Cover(t.uri, 320, Modifier.size(132.dp), RoundedCornerShape(16.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(t.title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.artist, color = Ink.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistScreen(vm: PlayerVM, bottomPad: Dp) {
    val tracks by vm.tracks.collectAsState()
    val favs by vm.favorites.collectAsState()
    val cur by vm.current.collectAsState()
    val list = remember(tracks, favs) { tracks.filter { it.uri in favs } }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("歌单")
        Text(
            "我的收藏 · ${list.size} 首", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        if (list.isEmpty()) {
            EmptyHint("还没有收藏\n在歌曲右侧的菜单里点“收藏”,\n或在播放页点星标")
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad)) {
                items(list, key = { it.uri }) { t ->
                    TrackRow(
                        t, cur?.uri == t.uri, true,
                        onClick = { vm.playTrack(list, t) },
                        onNext = { vm.playNext(t) },
                        onFav = { vm.toggleFav(t.uri) }
                    )
                }
            }
        }
    }
}

@Composable
fun SearchScreen(vm: PlayerVM, bottomPad: Dp) {
    val tracks by vm.tracks.collectAsState()
    val favs by vm.favorites.collectAsState()
    val cur by vm.current.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    val result = remember(tracks, q) {
        if (q.isBlank()) emptyList()
        else tracks.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("搜索")
        TextField(
            value = q, onValueChange = { q = it },
            placeholder = { Text("搜索歌名 / 艺术家 / 专辑") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Black.copy(alpha = 0.35f),
                unfocusedContainerColor = Color.Black.copy(alpha = 0.3f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Ink, unfocusedTextColor = Ink,
                cursorColor = Accent
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(8.dp))
        if (q.isNotBlank() && result.isEmpty()) {
            EmptyHint("没有找到相关歌曲")
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad)) {
                items(result, key = { it.uri }) { t ->
                    TrackRow(
                        t, cur?.uri == t.uri, t.uri in favs,
                        onClick = { vm.playTrack(result, t) },
                        onNext = { vm.playNext(t) },
                        onFav = { vm.toggleFav(t.uri) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingCard(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Color.Black.copy(alpha = 0.32f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Text(title, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
fun SettingsScreen(vm: PlayerVM, bottomPad: Dp) {
    val ctx = LocalContext.current
    val tracks by vm.tracks.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val root by vm.rootUri.collectAsState()
    val bg by vm.background.collectAsState()

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            vm.setFolder(uri)
        }
    }
    val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.setBackground(uri)
        }
    }
    val rootName = root?.let { Uri.parse(it).lastPathSegment } ?: "未选择"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPad)) {
        ScreenTitle("设置")
        SettingCard("音乐文件夹") {
            Text(rootName, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                if (scanning) "正在扫描…" else "已收录 ${tracks.size} 首歌曲",
                color = Ink.copy(alpha = 0.75f), fontSize = 14.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { pickFolder.launch(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
                ) { Text("选择文件夹") }
                OutlinedButton(onClick = { vm.rescan() }, enabled = root != null && !scanning) {
                    Text("重新扫描", color = Ink)
                }
            }
        }
        SettingCard("背景图片") {
            Text(
                if (bg != null) "已使用自定义背景" else "默认渐变背景",
                color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { pickBg.launch(arrayOf("image/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
                ) { Text("选择图片") }
                OutlinedButton(onClick = { vm.clearBackground() }, enabled = bg != null) {
                    Text("恢复默认", color = Ink)
                }
            }
        }
        SettingCard("关于") {
            Text("歌词:把同名 .lrc 放在歌曲旁边即可。", color = Ink.copy(alpha = 0.85f), fontSize = 14.sp)
            Text("音量:这是普通系统输出,音量走系统音量。", color = Ink.copy(alpha = 0.85f), fontSize = 14.sp)
        }
    }
}

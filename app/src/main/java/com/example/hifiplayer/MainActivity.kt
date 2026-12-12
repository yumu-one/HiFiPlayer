package com.example.hifiplayer

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { HifiTheme { Root() } }
    }
}

private val BottomPad = 200.dp

@Composable
fun Root(vm: PlayerVM = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(1) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    BackHandler(enabled = !showPlayer && tab != 1) { tab = 1 }

    Box(Modifier.fillMaxSize().background(Color(0xFF121216))) {
        AppBackground(vm)
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            when (tab) {
                0 -> HomeScreen(vm, BottomPad)
                1 -> LibraryScreen(vm, BottomPad, onSearch = { tab = 4 }, onSettings = { tab = 2 })
                2 -> SettingsScreen(vm, BottomPad)
                3 -> PlaylistScreen(vm, BottomPad)
                else -> SearchScreen(vm, BottomPad)
            }
        }
        BottomBars(vm, tab, { tab = it }, { showPlayer = true })
        AnimatedVisibility(
            visible = showPlayer,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            NowPlaying(vm) { showPlayer = false }
        }
    }
}

@Composable
fun BoxScope.BottomBars(vm: PlayerVM, tab: Int, onTab: (Int) -> Unit, onOpenPlayer: () -> Unit) {
    val cur by vm.current.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    Column(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        val t = cur
        if (t != null) {
            Row(
                Modifier.fillMaxWidth().height(74.dp)
                    .background(PillColor, RoundedCornerShape(40.dp))
                    .clickable(onClick = onOpenPlayer)
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Cover(t.uri, 128, Modifier.size(56.dp), CircleShape)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        t.title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        t.artist, color = Ink.copy(alpha = 0.8f), fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { vm.prev() }) {
                    Icon(Icons.Filled.SkipPrevious, null, tint = Ink, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { vm.togglePlay() }) {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null,
                        tint = Accent, modifier = Modifier.size(36.dp)
                    )
                }
                IconButton(onClick = { vm.next() }) {
                    Icon(Icons.Filled.SkipNext, null, tint = Ink, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Row(
            Modifier.fillMaxWidth().background(PillColor, RoundedCornerShape(40.dp)).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(Icons.Filled.Home, "首页", tab == 0) { onTab(0) }
            NavItem(Icons.Filled.MusicNote, "音乐库", tab == 1) { onTab(1) }
            NavItem(Icons.Filled.Settings, "设置", tab == 2) { onTab(2) }
            NavItem(Icons.Filled.Description, "歌单", tab == 3) { onTab(3) }
            NavItem(Icons.Filled.Search, "搜索", tab == 4) { onTab(4) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit
) {
    val tint = if (selected) Accent else Ink
    Column(
        Modifier.weight(1f)
            .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(34.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

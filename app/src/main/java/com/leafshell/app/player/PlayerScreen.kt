package com.leafshell.app.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.leafshell.app.data.*
import com.leafshell.app.spider.SpiderEngine
import com.leafshell.app.ui.LeafOlive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class OverlayPanel { NONE, KERNEL, EPISODES, SPEED }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    site: SiteConfig,
    vod: VodItem,
    route: PlayRoute,
    initialEpisodeIndex: Int,
    initialResumeMs: Long,
    settings: AppSettings,
    onSaveHistory: (HistoryItem) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { DualKernelPlayer(context) }

    var epIndex by remember { mutableIntStateOf(initialEpisodeIndex.coerceIn(0, (route.episodes.size - 1).coerceAtLeast(0))) }
    var kernel by remember { mutableStateOf(settings.defaultKernel) }
    var decode by remember { mutableStateOf(settings.defaultDecode) }
    var scale by remember { mutableStateOf(settings.defaultScale) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var showControls by remember { mutableStateOf(true) }
    var activePanel by remember { mutableStateOf(OverlayPanel.NONE) }
    var isLoading by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(initialResumeMs) }
    var durationMs by remember { mutableLongStateOf(0L) }

    // Force landscape while playing
    DisposableEffect(Unit) {
        val act = context as? Activity
        val prev = act?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            val pos = controller.currentPositionMs()
            val dur = controller.durationMs()
            val ep = route.episodes.getOrNull(epIndex)
            if (ep != null && pos > 1000L) {
                onSaveHistory(
                    HistoryItem(
                        siteKey = site.key,
                        siteName = site.name,
                        vodId = vod.vodId,
                        vodName = vod.vodName,
                        vodPic = vod.vodPic,
                        routeName = route.name,
                        episodeName = ep.name,
                        episodeIndex = epIndex,
                        totalEpisodes = route.episodes.size,
                        positionMs = pos,
                        durationMs = dur
                    )
                )
            }
            controller.release()
            act?.requestedOrientation = prev
        }
    }

    // Resolve and play episode whenever epIndex changes
    LaunchedEffect(epIndex) {
        val ep = route.episodes.getOrNull(epIndex) ?: return@LaunchedEffect
        isLoading = true
        val resolved = SpiderEngine.resolvePlay(context, site, route.name, ep.url)
        if (resolved == null) {
            isLoading = false
            Toast.makeText(context, "播放地址解析失败", Toast.LENGTH_SHORT).show()
            return@LaunchedEffect
        }
        val startMs = if (epIndex == initialEpisodeIndex) initialResumeMs else 0L
        controller.play(resolved, kernel, decode, startMs)
        isLoading = false
    }

    // Poll progress
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            positionMs = controller.currentPositionMs()
            durationMs = controller.durationMs()
        }
    }

    // Auto-hide controls after 5s when no popup is open
    LaunchedEffect(showControls, activePanel) {
        if (showControls && activePanel == OverlayPanel.NONE) {
            delay(5000)
            showControls = false
        }
    }

    BackHandler {
        if (activePanel != OverlayPanel.NONE) {
            activePanel = OverlayPanel.NONE
        } else if (showControls) {
            showControls = false
        } else {
            onBack()
        }
    }

    val currentEp = route.episodes.getOrNull(epIndex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        if (!showControls) {
                            controller.togglePlayPause()
                            showControls = true
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (!showControls) {
                            controller.seekTo(positionMs + 10_000L)
                            showControls = true
                            true
                        } else false
                    }
                    Key.DirectionLeft -> {
                        if (!showControls) {
                            controller.seekTo(positionMs - 10_000L)
                            showControls = true
                            true
                        } else false
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!showControls) {
                            showControls = true
                            true
                        } else false
                    }
                    else -> false
                }
            }
            .clickable {
                if (activePanel != OverlayPanel.NONE) activePanel = OverlayPanel.NONE
                else showControls = !showControls
            }
    ) {
        // Video surface
        if (kernel == PlayerKernel.MPV) {
            AndroidView(
                factory = { ctx -> SurfaceView(ctx).also { controller.attachMpvSurfaceView(it) } },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = controller.exoPlayer
                        resizeMode = controller.exoResizeMode()
                    }
                },
                update = { pv ->
                    pv.player = controller.exoPlayer
                    pv.resizeMode = controller.exoResizeMode()
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Loading indicator (only while resolving or genuinely buffering)
        if (isLoading || controller.isBuffering()) {
            CircularProgressIndicator(
                color = LeafOlive,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Controls overlay
        if (showControls) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    text = vod.vodName,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${site.name} · ${currentEp?.name.orEmpty()}",
                    color = Color(0xCCFFFFFF),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(formatTime(positionMs), color = Color.White, fontSize = 11.sp)
                    Slider(
                        value = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac ->
                            if (durationMs > 0L) controller.seekTo((frac * durationMs).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = LeafOlive,
                            inactiveTrackColor = Color(0x55FFFFFF)
                        ),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Text(formatTime(durationMs), color = Color.White, fontSize = 11.sp)
                }

                // Compact single-row bottom toolbar (ArcaneTV v7.6.6 style: 32dp height, 9dp h-pad, 4dp gap, 12sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (epIndex + 1 < route.episodes.size) {
                        PlayerPill("下一集") { epIndex += 1 }
                    }
                    PlayerPill("选集") {
                        activePanel = if (activePanel == OverlayPanel.EPISODES) OverlayPanel.NONE else OverlayPanel.EPISODES
                    }
                    PlayerPill("倍速 ${speed}x") {
                        activePanel = if (activePanel == OverlayPanel.SPEED) OverlayPanel.NONE else OverlayPanel.SPEED
                    }
                    PlayerPill("内核 ${kernel.label}") {
                        activePanel = if (activePanel == OverlayPanel.KERNEL) OverlayPanel.NONE else OverlayPanel.KERNEL
                    }
                    PlayerPill("画面 ${scale.label}") {
                        scale = controller.cycleScale()
                    }
                    PlayerPill("解码 ${decode.shortLabel}") {
                        decode = controller.toggleDecode()
                    }
                }
            }
        }

        // Auto-dismiss 2-option Kernel Picker popup
        if (activePanel == OverlayPanel.KERNEL) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE1F231E))
                    .padding(18.dp)
                    .width(260.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("内核切换", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    PlayerKernel.entries.forEach { option ->
                        val selected = option == kernel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) LeafOlive else Color(0x33FFFFFF))
                                .clickable {
                                    kernel = option
                                    controller.switchKernel(option)
                                    activePanel = OverlayPanel.NONE
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(option.label, color = Color.White, fontSize = 14.sp)
                            if (selected) Text("当前", color = Color(0xFFE8F5E0), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Speed picker popup (auto-dismiss on click)
        if (activePanel == OverlayPanel.SPEED) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE1F231E))
                    .padding(18.dp)
                    .width(240.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("倍速", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                        val selected = sp == speed
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) LeafOlive else Color(0x33FFFFFF))
                                .clickable {
                                    speed = sp
                                    controller.setPlaybackSpeed(sp)
                                    activePanel = OverlayPanel.NONE
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${sp}x", color = Color.White, fontSize = 13.sp)
                            if (selected) Text("当前", color = Color(0xFFE8F5E0), fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Episode picker drawer
        if (activePanel == OverlayPanel.EPISODES) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(260.dp)
                    .background(Color(0xEE1A1E19))
                    .padding(16.dp)
            ) {
                Column {
                    Text("选集 (${route.episodes.size})", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(route.episodes) { idx, ep ->
                            val selected = idx == epIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) LeafOlive else Color(0x28FFFFFF))
                                    .clickable {
                                        epIndex = idx
                                        activePanel = OverlayPanel.NONE
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Text(ep.name, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerPill(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x55FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

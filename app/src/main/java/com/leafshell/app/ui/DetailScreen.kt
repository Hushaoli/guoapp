package com.leafshell.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leafshell.app.data.*
import com.leafshell.app.spider.SpiderEngine

@Composable
fun DetailScreen(
    site: SiteConfig,
    initialVod: VodItem,
    settings: AppSettings,
    onPlay: (SiteConfig, VodItem, PlayRoute, Int, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isTv = isTvLayout()
    BackHandler(onBack = onBack)

    var detail by remember(site, initialVod) { mutableStateOf(initialVod) }
    var loading by remember(site, initialVod) { mutableStateOf(true) }
    var selectedRouteIdx by remember(site, initialVod) { mutableIntStateOf(0) }

    LaunchedEffect(site, initialVod) {
        loading = true
        val fetched = SpiderEngine.loadDetail(context, site, initialVod.vodId)
        if (fetched != null) {
            detail = fetched.copy(
                vodPic = fetched.vodPic.ifBlank { initialVod.vodPic },
                vodName = fetched.vodName.ifBlank { initialVod.vodName },
                rating = fetched.rating.ifBlank { initialVod.rating }
            )
        }
        loading = false
    }

    val routes = remember(detail) { detail.parseRoutes() }
    val activeRoute = routes.getOrNull(selectedRouteIdx.coerceIn(0, (routes.size - 1).coerceAtLeast(0)))
    val epColumns = if (isTv) 6 else 3

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LeafBg)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = LeafTextPrimary)
            }
            Text(
                text = detail.vodName,
                color = LeafTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (site.name.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(LeafOliveLight)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(site.name, color = LeafOlive, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(epColumns),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Header card: Poster + metadata + Play button
            item(span = { GridItemSpan(epColumns) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LeafSurface)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SmartPosterImage(
                        title = detail.vodName,
                        picUrl = detail.vodPic,
                        enablePublicCover = settings.enablePublicCover,
                        modifier = Modifier
                            .width(if (isTv) 130.dp else 104.dp)
                            .aspectRatio(0.70f)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = detail.vodName,
                            color = LeafTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = detail.subtitle.ifBlank { detail.vodRemarks }
                        if (meta.isNotBlank()) {
                            Text(meta, color = LeafTextSecondary, fontSize = 12.sp, maxLines = 2)
                        }
                        if (detail.vodDirector.isNotBlank()) {
                            Text("导演：${detail.vodDirector}", color = LeafTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (detail.vodActor.isNotBlank()) {
                            Text("主演：${detail.vodActor}", color = LeafTextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(6.dp))
                        if (activeRoute != null && activeRoute.episodes.isNotEmpty()) {
                            Button(
                                onClick = { onPlay(site, detail, activeRoute, 0, 0L) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LeafOlive),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("立即播放", color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }

            // Synopsis
            if (detail.vodContent.isNotBlank()) {
                item(span = { GridItemSpan(epColumns) }) {
                    val cleanDesc = remember(detail.vodContent) {
                        detail.vodContent.replace(Regex("<[^>]+>"), "").trim()
                    }
                    if (cleanDesc.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LeafSurface)
                                .padding(12.dp)
                        ) {
                            Text("简介", color = LeafTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text(cleanDesc, color = LeafTextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }

            // Routes & Episodes
            if (loading) {
                item(span = { GridItemSpan(epColumns) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = LeafOlive)
                    }
                }
            } else if (routes.isEmpty()) {
                item(span = { GridItemSpan(epColumns) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无可播放线路（如果是豆瓣条目，请通过搜索页跨网盘匹配资源）", color = LeafTextSecondary, fontSize = 12.sp)
                    }
                }
            } else {
                item(span = { GridItemSpan(epColumns) }) {
                    Column {
                        Text("播放线路", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(routes) { idx, route ->
                                PillChip(
                                    text = "${route.name} (${route.episodes.size})",
                                    selected = idx == selectedRouteIdx,
                                    onClick = { selectedRouteIdx = idx }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("选集", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (activeRoute != null) {
                    itemsIndexed(activeRoute.episodes) { idx, ep ->
                        PillChip(
                            text = ep.name,
                            selected = false,
                            onClick = { onPlay(site, detail, activeRoute, idx, 0L) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

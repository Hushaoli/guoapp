package com.leafshell.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leafshell.app.data.*
import com.leafshell.app.spider.HomePayload
import com.leafshell.app.spider.SpiderEngine

@Composable
fun DoubanHomeScreen(
    config: ShellConfig,
    settings: AppSettings,
    history: List<HistoryItem>,
    onOpenSearch: () -> Unit,
    onOpenDetail: (SiteConfig, VodItem) -> Unit,
    onResumeHistory: (HistoryItem) -> Unit,
    onGoConfig: () -> Unit
) {
    val context = LocalContext.current
    val isTv = isTvLayout()

    if (!config.isImported) {
        EmptyShellView(
            title = "尚未导入配置或 JAR",
            subtitle = "请先在「配置」页面导入远程配置、本地 JSON 或本地 JAR（支持 XY / PG / ZX）",
            actionText = "去导入配置",
            onAction = onGoConfig
        )
        return
    }

    val homeSite = remember(config) {
        config.sites.firstOrNull { it.isDoubanOrHome }
            ?: config.sites.firstOrNull { !it.isConfigCenter }
            ?: config.sites.firstOrNull()
    }

    if (homeSite == null) {
        EmptyShellView(
            title = "当前配置暂无可浏览站点",
            subtitle = "请检查已导入的配置文件或 JAR 包",
            actionText = "管理配置",
            onAction = onGoConfig
        )
        return
    }

    var payload by remember(homeSite) { mutableStateOf(HomePayload()) }
    var selectedCatId by remember(homeSite) { mutableStateOf("__home__") }
    var selectedFilters by remember(homeSite) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var items by remember(homeSite) { mutableStateOf<List<VodItem>>(emptyList()) }
    var page by remember(homeSite) { mutableIntStateOf(1) }
    var loading by remember(homeSite) { mutableStateOf(true) }

    // Load home categories + initial videos
    LaunchedEffect(homeSite) {
        loading = true
        val res = SpiderEngine.loadHome(context, homeSite)
        payload = res
        if (res.videos.isNotEmpty()) {
            items = res.videos
            selectedCatId = "__home__"
        } else if (res.categories.isNotEmpty()) {
            val firstTid = res.categories.first().typeId
            selectedCatId = firstTid
            items = SpiderEngine.loadCategory(context, homeSite, firstTid, 1, HashMap())
        } else {
            items = emptyList()
        }
        loading = false
    }

    // Load category / filter changes
    LaunchedEffect(selectedCatId, selectedFilters, page) {
        if (selectedCatId == "__home__") {
            if (payload.videos.isNotEmpty()) items = payload.videos
            return@LaunchedEffect
        }
        loading = true
        val filterMap = HashMap<String, String>()
        selectedFilters.forEach { (k, v) -> if (v.isNotBlank()) filterMap[k] = v }
        val fetched = SpiderEngine.loadCategory(context, homeSite, selectedCatId, page, filterMap)
        items = if (page == 1) fetched else (items + fetched).distinctBy { it.vodId }
        loading = false
    }

    val activeFilterGroups = remember(payload, selectedCatId) {
        if (selectedCatId == "__home__") emptyList()
        else payload.filters[selectedCatId].orEmpty()
    }

    val columns = if (isTv) 6 else 3

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LeafBg)
    ) {
        // Top clean search bar (no right-side "历史" button)
        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            CleanSearchBar(onClick = onOpenSearch)
        }

        // Category pills row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                PillChip(
                    text = "首页",
                    selected = selectedCatId == "__home__",
                    onClick = {
                        selectedCatId = "__home__"
                        selectedFilters = emptyMap()
                        page = 1
                    }
                )
            }
            items(payload.categories) { cat ->
                PillChip(
                    text = cat.typeName,
                    selected = selectedCatId == cat.typeId,
                    onClick = {
                        selectedCatId = cat.typeId
                        selectedFilters = emptyMap()
                        page = 1
                    }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Main scrollable content (filters + watch history + poster grid)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Multi-row filter pills (v45 style: 类型 / 地区 / 年份 / 排序)
            if (activeFilterGroups.isNotEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeFilterGroups.forEach { group ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = group.name,
                                    color = LeafTextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.width(38.dp)
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(group.options) { opt ->
                                        val cur = selectedFilters[group.key].orEmpty()
                                        PillChip(
                                            text = opt.name,
                                            selected = cur == opt.value,
                                            onClick = {
                                                selectedFilters = selectedFilters.toMutableMap().apply {
                                                    put(group.key, opt.value)
                                                }
                                                page = 1
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Horizontal watch history strip on Home tab (1000720433.jpg style)
            if (selectedCatId == "__home__" && history.isNotEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Column(modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                        Text(
                            text = "历史观看",
                            color = LeafTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(history.take(12), key = { "${it.siteKey}:${it.vodId}" }) { h ->
                                HistoryCard(
                                    item = h,
                                    enablePublicCover = settings.enablePublicCover,
                                    onClick = { onResumeHistory(h) }
                                )
                            }
                        }
                    }
                }
            }

            if (loading && items.isEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = LeafOlive)
                    }
                }
            } else {
                items(items, key = { "${it.siteKey}:${it.vodId}:${it.vodName}" }) { vod ->
                    PosterCard(
                        item = vod,
                        enablePublicCover = settings.enablePublicCover,
                        onClick = { onOpenDetail(homeSite, vod) }
                    )
                }

                if (selectedCatId != "__home__" && items.isNotEmpty()) {
                    item(span = { GridItemSpan(columns) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            TextButton(onClick = { page += 1 }) {
                                Text(
                                    text = if (loading) "加载中..." else "加载更多",
                                    color = LeafOlive,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

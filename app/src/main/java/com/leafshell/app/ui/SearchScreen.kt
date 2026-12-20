package com.leafshell.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leafshell.app.data.*
import com.leafshell.app.spider.SpiderEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    config: ShellConfig,
    settings: AppSettings,
    searchHistory: List<String>,
    onAddHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenDetail: (SiteConfig, VodItem) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTv = isTvLayout()

    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<SearchSuggestion>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var resultsBySite by remember { mutableStateOf<Map<String, List<VodItem>>>(emptyMap()) }
    var selectedSiteKey by remember { mutableStateOf<String?>(null) }

    val searchableSites = remember(config) {
        config.sites.filter { it.searchable != 0 && !it.isConfigCenter }
            .sortedByDescending { it.isNetdisk }
    }

    BackHandler {
        if (submittedQuery.isNotBlank()) {
            submittedQuery = ""
            resultsBySite = emptyMap()
        } else {
            onBack()
        }
    }

    // Live Arcane-style suggestions while typing
    LaunchedEffect(query) {
        if (query.isBlank() || query == submittedQuery) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(220)
        suggestions = SearchSuggestApi.suggest(query)
    }

    fun executeSearch(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        query = clean
        submittedQuery = clean
        suggestions = emptyList()
        onAddHistory(clean)
        searching = true
        resultsBySite = emptyMap()
        selectedSiteKey = null

        scope.launch {
            val map = LinkedHashMap<String, List<VodItem>>()
            val jobs = searchableSites.map { site ->
                async {
                    val list = runCatching { SpiderEngine.searchSite(context, site, clean) }.getOrDefault(emptyList())
                    site to list
                }
            }
            val pairs = jobs.awaitAll()
            for ((site, list) in pairs) {
                if (list.isNotEmpty()) {
                    map[site.key] = list
                }
            }
            resultsBySite = map
            selectedSiteKey = map.keys.firstOrNull()
            searching = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LeafBg)
    ) {
        // Search Header (1000720435.jpg style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = LeafTextPrimary)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(LeafSurface)
                    .border(1.dp, LeafDivider, RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = LeafTextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.isBlank()) {
                            submittedQuery = ""
                            resultsBySite = emptyMap()
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = LeafTextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(LeafOlive),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("搜索影视 / 剧集 / 综艺", color = LeafTextSecondary, fontSize = 14.sp)
                        }
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            query = ""
                            submittedQuery = ""
                            resultsBySite = emptyMap()
                            suggestions = emptyList()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "清空", tint = LeafTextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(LeafOlive)
                    .clickable { executeSearch(query) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        // Body state machine:
        // 1. Submitted search results (Phone: Left netdisk rail + Right grid; TV: Top netdisk bar + Bottom grid)
        // 2. Typing live suggestions (Arcane style with "电影"/"剧集" right tag)
        // 3. Empty query -> persisted Search History
        when {
            submittedQuery.isNotBlank() -> {
                if (searching && resultsBySite.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = LeafOlive)
                            Spacer(Modifier.height(10.dp))
                            Text("正在并发搜索 ${searchableSites.size} 个站点...", color = LeafTextSecondary, fontSize = 13.sp)
                        }
                    }
                } else if (resultsBySite.isEmpty()) {
                    EmptyShellView(
                        title = "未找到「$submittedQuery」",
                        subtitle = if (searchableSites.isEmpty()) "请先在「配置」中导入包含可搜索站点的配置" else "换个关键词试试"
                    )
                } else {
                    val matchedSites = searchableSites.filter { resultsBySite.containsKey(it.key) }
                    val activeSite = matchedSites.firstOrNull { it.key == selectedSiteKey } ?: matchedSites.first()
                    val activeItems = resultsBySite[activeSite.key].orEmpty()

                    if (isTv) {
                        // TV / Landscape: Top netdisk/site bar + Bottom grid
                        Column(modifier = Modifier.fillMaxSize()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(matchedSites, key = { it.key }) { site ->
                                    val count = resultsBySite[site.key]?.size ?: 0
                                    PillChip(
                                        text = "${site.name} ($count)",
                                        selected = site.key == activeSite.key,
                                        onClick = { selectedSiteKey = site.key }
                                    )
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(5),
                                contentPadding = PaddingValues(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(activeItems, key = { "${it.siteKey}:${it.vodId}:${it.vodName}" }) { vod ->
                                    PosterCard(
                                        item = vod,
                                        enablePublicCover = settings.enablePublicCover,
                                        onClick = { onOpenDetail(activeSite, vod) }
                                    )
                                }
                            }
                        }
                    } else {
                        // Phone: Left netdisk/site rail + Right matching movies/TV grid
                        Row(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = Modifier
                                    .width(104.dp)
                                    .fillMaxHeight()
                                    .background(LeafSurface),
                                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(matchedSites, key = { it.key }) { site ->
                                    val selected = site.key == activeSite.key
                                    val count = resultsBySite[site.key]?.size ?: 0
                                    var focused by remember { mutableStateOf(false) }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) LeafOliveLight else Color.Transparent)
                                            .then(
                                                if (focused) Modifier.border(1.5.dp, LeafOlive, RoundedCornerShape(10.dp))
                                                else Modifier
                                            )
                                            .onFocusChanged { focused = it.isFocused }
                                            .focusable()
                                            .clickable { selectedSiteKey = site.key }
                                            .padding(horizontal = 8.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = site.name,
                                            color = if (selected) LeafOlive else LeafTextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${count} 条",
                                            color = LeafTextSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                items(activeItems, key = { "${it.siteKey}:${it.vodId}:${it.vodName}" }) { vod ->
                                    PosterCard(
                                        item = vod,
                                        enablePublicCover = settings.enablePublicCover,
                                        onClick = { onOpenDetail(activeSite, vod) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            query.isNotBlank() && suggestions.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    items(suggestions, key = { "${it.title}:${it.typeLabel}" }) { sug ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { executeSearch(sug.title) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = LeafTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = sug.title,
                                color = LeafTextPrimary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (sug.typeLabel.isNotBlank()) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = sug.typeLabel,
                                    color = LeafTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        HorizontalDivider(color = LeafDivider, thickness = 0.5.dp)
                    }
                }
            }

            else -> {
                // Search history (kept inside SearchScreen even though Home bar has no "历史" button)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (searchHistory.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "搜索记录",
                                color = LeafTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(onClick = onClearHistory, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "清空记录",
                                    tint = LeafTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(searchHistory) { h ->
                                PillChip(text = h, selected = false, onClick = { executeSearch(h) })
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("输入片名获取实时影视联想并跨网盘搜索", color = LeafTextSecondary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

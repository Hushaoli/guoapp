package com.leafshell.app.ui

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leafshell.app.data.*
import com.leafshell.app.spider.HomePayload
import com.leafshell.app.spider.JarConfigParser
import com.leafshell.app.spider.SpiderEngine
import kotlinx.coroutines.launch

@Composable
fun ConfigScreen(
    config: ShellConfig,
    onConfigUpdated: (ShellConfig) -> Unit,
    onClearConfig: () -> Unit,
    onOpenSite: (SiteConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var remoteUrl by remember { mutableStateOf(if (config.sourceType == "remote") config.sourceLabel else "") }
    var busy by remember { mutableStateOf(false) }

    fun queryDisplayName(uri: Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else fallback
            } ?: fallback
        }.getOrDefault(fallback)
    }

    val jsonPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            runCatching {
                val name = queryDisplayName(uri, "local.json")
                JarConfigParser.importLocalJson(context, uri, name)
            }.onSuccess { parsed ->
                onConfigUpdated(parsed)
                Toast.makeText(context, "已导入 ${parsed.sites.size} 个站点 (${parsed.jarProfile})", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "导入 JSON 失败", Toast.LENGTH_LONG).show()
            }
            busy = false
        }
    }

    val jarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            runCatching {
                val name = queryDisplayName(uri, "spider.jar")
                JarConfigParser.importLocalJar(context, uri, name)
            }.onSuccess { parsed ->
                onConfigUpdated(parsed)
                Toast.makeText(context, "已识别 ${parsed.jarProfile} JAR，共 ${parsed.sites.size} 个站点", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "导入 JAR 失败", Toast.LENGTH_LONG).show()
            }
            busy = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LeafBg),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "配置与 JAR 管理",
                color = LeafTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "纯空壳模式：支持远程配置 URL、本地 JSON、本地 JAR（自动识别 XY / PG / ZX 及通用 CatVod）",
                color = LeafTextSecondary,
                fontSize = 12.sp
            )
        }

        // Import card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LeafSurface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("导入远程配置链接", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = remoteUrl,
                        onValueChange = { remoteUrl = it },
                        singleLine = true,
                        placeholder = { Text("https://.../config.json", fontSize = 13.sp) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = !busy && remoteUrl.isNotBlank(),
                        onClick = {
                            scope.launch {
                                busy = true
                                runCatching {
                                    JarConfigParser.importRemote(context, remoteUrl)
                                }.onSuccess { parsed ->
                                    onConfigUpdated(parsed)
                                    Toast.makeText(context, "远程导入成功 (${parsed.sites.size} 站点)", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "远程导入失败", Toast.LENGTH_LONG).show()
                                }
                                busy = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LeafOlive)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("导入")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { jsonPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = LeafOlive, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导入本地 JSON", color = LeafTextPrimary, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { jarPicker.launch(arrayOf("application/java-archive", "application/octet-stream", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = LeafOlive, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导入本地 JAR", color = LeafTextPrimary, fontSize = 13.sp)
                    }
                }

                if (busy) {
                    LinearProgressIndicator(color = LeafOlive, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        if (!config.isImported) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LeafSurface)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("当前为空壳状态", color = LeafTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text("导入配置或 JAR 后，这里将显示识别到的网盘配置中心与站点列表", color = LeafTextSecondary, fontSize = 12.sp)
                }
            }
        } else {
            // Active config summary
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LeafOliveLight)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("当前生效配置", color = LeafOlive, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(LeafOlive)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(config.jarProfile.ifBlank { "JSON" }, color = Color.White, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = config.sourceLabel,
                            color = LeafTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "已加载 ${config.sites.size} 个站点",
                            color = LeafTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = {
                        onClearConfig()
                        Toast.makeText(context, "已清空配置，恢复空壳", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "清空", tint = LeafOlive)
                    }
                }
            }

            // Config Center / Netdisk Config sites first
            val configSites = config.sites.filter { it.isConfigCenter }
            val otherSites = config.sites.filterNot { it.isConfigCenter }

            if (configSites.isNotEmpty()) {
                item {
                    Text("网盘 / 配置中心", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                items(configSites, key = { "cfg:${it.key}" }) { site ->
                    SiteRowCard(site = site, highlight = true, onClick = { onOpenSite(site) })
                }
            }

            if (otherSites.isNotEmpty()) {
                item {
                    Text("站点列表 (${otherSites.size})", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                items(otherSites, key = { "site:${it.key}" }) { site ->
                    SiteRowCard(site = site, highlight = false, onClick = { onOpenSite(site) })
                }
            }
        }
    }
}

@Composable
private fun SiteRowCard(
    site: SiteConfig,
    highlight: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) LeafOliveLight else LeafSurface)
            .then(
                if (focused) Modifier.border(2.dp, LeafOlive, RoundedCornerShape(12.dp))
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (highlight) {
            Icon(Icons.Rounded.Settings, contentDescription = null, tint = LeafOlive, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = site.name,
                color = if (highlight) LeafOlive else LeafTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${site.api}${if (site.ext.isNotBlank()) " · ${site.ext.take(28)}" else ""}",
                color = LeafTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (site.isNetdisk) "网盘" else if (site.isConfigCenter) "配置" else "站点",
            color = LeafTextSecondary,
            fontSize = 11.sp
        )
    }
}

/**
 * Direct site browser (used for opening 配置中心 / 网盘配置 or any individual netdisk/site).
 */
@Composable
fun SiteBrowseScreen(
    site: SiteConfig,
    settings: AppSettings,
    onOpenDetail: (SiteConfig, VodItem) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isTv = isTvLayout()
    BackHandler(onBack = onBack)

    var payload by remember(site) { mutableStateOf(HomePayload()) }
    var selectedCatId by remember(site) { mutableStateOf("__home__") }
    var items by remember(site) { mutableStateOf<List<VodItem>>(emptyList()) }
    var loading by remember(site) { mutableStateOf(true) }

    LaunchedEffect(site) {
        loading = true
        val res = SpiderEngine.loadHome(context, site)
        payload = res
        if (res.videos.isNotEmpty()) {
            items = res.videos
            selectedCatId = "__home__"
        } else if (res.categories.isNotEmpty()) {
            selectedCatId = res.categories.first().typeId
            items = SpiderEngine.loadCategory(context, site, selectedCatId, 1, HashMap())
        }
        loading = false
    }

    LaunchedEffect(selectedCatId) {
        if (selectedCatId == "__home__") {
            if (payload.videos.isNotEmpty()) items = payload.videos
            return@LaunchedEffect
        }
        loading = true
        items = SpiderEngine.loadCategory(context, site, selectedCatId, 1, HashMap())
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LeafBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = LeafTextPrimary)
            }
            Text(site.name, color = LeafTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }

        if (payload.categories.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(payload.categories) { cat ->
                    PillChip(
                        text = cat.typeName,
                        selected = selectedCatId == cat.typeId,
                        onClick = { selectedCatId = cat.typeId }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (loading && items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LeafOlive)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isTv) 6 else 3),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { "${it.siteKey}:${it.vodId}:${it.vodName}" }) { vod ->
                    PosterCard(
                        item = vod,
                        enablePublicCover = settings.enablePublicCover,
                        onClick = { onOpenDetail(site, vod) }
                    )
                }
            }
        }
    }
}

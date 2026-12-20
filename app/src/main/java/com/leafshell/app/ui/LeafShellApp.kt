package com.leafshell.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leafshell.app.data.*
import com.leafshell.app.player.PlayerScreen
import com.leafshell.app.spider.SpiderEngine

private enum class MainTab(val label: String) {
    DOUBAN("豆瓣"),
    CONFIG("配置"),
    SETTINGS("设置")
}

private sealed class ActiveScreen {
    data object Tabs : ActiveScreen()
    data object Search : ActiveScreen()
    data class SiteBrowse(val site: SiteConfig) : ActiveScreen()
    data class Detail(val site: SiteConfig, val vod: VodItem, val fromSearch: Boolean = false) : ActiveScreen()
    data class Player(
        val site: SiteConfig,
        val vod: VodItem,
        val route: PlayRoute,
        val episodeIndex: Int,
        val resumeMs: Long
    ) : ActiveScreen()
}

@Composable
fun LeafShellApp() {
    val context = LocalContext.current
    val store = remember { PrefsStore(context) }

    var config by remember { mutableStateOf(store.loadConfig()) }
    var settings by remember { mutableStateOf(store.loadSettings()) }
    var watchHistory by remember { mutableStateOf(store.loadHistory()) }
    var searchHistory by remember { mutableStateOf(store.loadSearchHistory()) }

    var currentTab by remember { mutableStateOf(MainTab.DOUBAN) }
    var screen by remember { mutableStateOf<ActiveScreen>(ActiveScreen.Tabs) }

    LaunchedEffect(config) {
        SpiderEngine.setConfig(config)
    }

    when (val s = screen) {
        is ActiveScreen.Player -> {
            PlayerScreen(
                site = s.site,
                vod = s.vod,
                route = s.route,
                initialEpisodeIndex = s.episodeIndex,
                initialResumeMs = s.resumeMs,
                settings = settings,
                onSaveHistory = { item ->
                    store.upsertHistory(item)
                    watchHistory = store.loadHistory()
                },
                onBack = { screen = ActiveScreen.Detail(s.site, s.vod) }
            )
        }

        is ActiveScreen.Detail -> {
            DetailScreen(
                site = s.site,
                initialVod = s.vod,
                settings = settings,
                onPlay = { site, vod, route, epIdx, resumeMs ->
                    screen = ActiveScreen.Player(site, vod, route, epIdx, resumeMs)
                },
                onBack = { screen = if (s.fromSearch) ActiveScreen.Search else ActiveScreen.Tabs }
            )
        }

        is ActiveScreen.SiteBrowse -> {
            SiteBrowseScreen(
                site = s.site,
                settings = settings,
                onOpenDetail = { site, vod ->
                    screen = ActiveScreen.Detail(site, vod, fromSearch = false)
                },
                onBack = { screen = ActiveScreen.Tabs }
            )
        }

        is ActiveScreen.Search -> {
            SearchScreen(
                config = config,
                settings = settings,
                searchHistory = searchHistory,
                onAddHistory = { q ->
                    store.addSearchQuery(q)
                    searchHistory = store.loadSearchHistory()
                },
                onClearHistory = {
                    store.clearSearchHistory()
                    searchHistory = emptyList()
                },
                onOpenDetail = { site, vod ->
                    screen = ActiveScreen.Detail(site, vod, fromSearch = true)
                },
                onBack = { screen = ActiveScreen.Tabs }
            )
        }

        ActiveScreen.Tabs -> {
            Scaffold(
                containerColor = LeafBg,
                bottomBar = {
                    NavigationBar(
                        containerColor = LeafSurface,
                        tonalElevation = 0.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val icon = when (tab) {
                                MainTab.DOUBAN -> Icons.Rounded.PlayCircleOutline
                                MainTab.CONFIG -> Icons.Rounded.FolderCopy
                                MainTab.SETTINGS -> Icons.Rounded.Tune
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label, fontSize = 12.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = LeafOlive,
                                    selectedTextColor = LeafOlive,
                                    indicatorColor = LeafOliveLight,
                                    unselectedIconColor = LeafTextSecondary,
                                    unselectedTextColor = LeafTextSecondary
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LeafBg)
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        MainTab.DOUBAN -> DoubanHomeScreen(
                            config = config,
                            settings = settings,
                            history = watchHistory,
                            onOpenSearch = { screen = ActiveScreen.Search },
                            onOpenDetail = { site, vod ->
                                screen = ActiveScreen.Detail(site, vod, fromSearch = false)
                            },
                            onResumeHistory = { h ->
                                val site = config.sites.firstOrNull { it.key == h.siteKey }
                                    ?: config.sites.firstOrNull()
                                if (site != null) {
                                    screen = ActiveScreen.Detail(
                                        site = site,
                                        vod = VodItem(
                                            vodId = h.vodId,
                                            vodName = h.vodName,
                                            vodPic = h.vodPic,
                                            siteKey = site.key,
                                            siteName = site.name
                                        )
                                    )
                                }
                            },
                            onGoConfig = { currentTab = MainTab.CONFIG }
                        )

                        MainTab.CONFIG -> ConfigScreen(
                            config = config,
                            onConfigUpdated = { newCfg ->
                                store.saveConfig(newCfg)
                                config = newCfg
                            },
                            onClearConfig = {
                                store.clearConfig()
                                config = ShellConfig()
                            },
                            onOpenSite = { site ->
                                screen = ActiveScreen.SiteBrowse(site)
                            }
                        )

                        MainTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            onUpdateSettings = { newSettings ->
                                store.saveSettings(newSettings)
                                settings = newSettings
                            },
                            onClearWatchHistory = {
                                store.clearHistory()
                                watchHistory = emptyList()
                            },
                            onClearSearchHistory = {
                                store.clearSearchHistory()
                                searchHistory = emptyList()
                            }
                        )
                    }
                }
            }
        }
    }
}

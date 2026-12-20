package com.leafshell.app.data

data class SiteConfig(
    val key: String,
    val name: String,
    val api: String,
    val type: Int = 3,
    val searchable: Int = 1,
    val quickSearch: Int = 1,
    val filterable: Int = 1,
    val ext: String = "",
    val jar: String = ""
) {
    val isConfigCenter: Boolean
        get() = name.contains("配置") || key.contains("config", true) || key.contains("peizhi", true) || api.contains("Config", true)

    val isDoubanOrHome: Boolean
        get() = name.contains("豆瓣") || key.contains("douban", true) || api.contains("Douban", true) || api.contains("Home", true)

    val isNetdisk: Boolean
        get() = listOf("夸克", "百度", "迅雷", "UC", "阿里", "115", "天翼", "网盘", "云盘", "光鸭", "Quark", "Baidu", "Ali", "Pan")
            .any { name.contains(it, true) || key.contains(it, true) || api.contains(it, true) }
}

data class ShellConfig(
    val sourceLabel: String = "",
    val sourceType: String = "", // "remote" | "local_json" | "local_jar"
    val spiderUrl: String = "",
    val localJarPath: String = "",
    val jarProfile: String = "", // "XYCinema" | "PG" | "ZX" | "Generic"
    val sites: List<SiteConfig> = emptyList()
) {
    val isImported: Boolean get() = sites.isNotEmpty() || localJarPath.isNotBlank() || spiderUrl.isNotBlank()
}

data class CategoryTab(
    val typeId: String,
    val typeName: String
)

data class FilterOption(
    val name: String,
    val value: String
)

data class FilterGroup(
    val key: String,
    val name: String,
    val options: List<FilterOption>
)

data class VodItem(
    val vodId: String,
    val vodName: String,
    val vodPic: String = "",
    val vodRemarks: String = "",
    val vodYear: String = "",
    val vodArea: String = "",
    val vodTag: String = "",
    val vodContent: String = "",
    val vodActor: String = "",
    val vodDirector: String = "",
    val vodPlayFrom: String = "",
    val vodPlayUrl: String = "",
    val siteKey: String = "",
    val siteName: String = "",
    val rating: String = ""
) {
    val subtitle: String
        get() = listOf(vodYear, vodArea, vodTag).filter { it.isNotBlank() }.joinToString(" / ")

    fun parseRoutes(): List<PlayRoute> {
        if (vodPlayFrom.isBlank() || vodPlayUrl.isBlank()) return emptyList()
        val froms = vodPlayFrom.split("$$$")
        val urls = vodPlayUrl.split("$$$")
        return froms.indices.mapNotNull { idx ->
            val rawGroup = urls.getOrNull(idx).orEmpty()
            val episodes = rawGroup.split("#").mapNotNull { item ->
                val parts = item.split("$", limit = 2)
                if (parts.size == 2 && parts[1].isNotBlank()) {
                    PlayEpisode(name = parts[0].ifBlank { "正片" }, url = parts[1])
                } else if (parts.size == 1 && parts[0].isNotBlank()) {
                    PlayEpisode(name = "正片", url = parts[0])
                } else null
            }
            if (episodes.isEmpty()) null
            else PlayRoute(name = froms[idx].ifBlank { "线路${idx + 1}" }, episodes = episodes)
        }
    }
}

data class PlayRoute(
    val name: String,
    val episodes: List<PlayEpisode>
)

data class PlayEpisode(
    val name: String,
    val url: String
)

data class HistoryItem(
    val siteKey: String,
    val siteName: String,
    val vodId: String,
    val vodName: String,
    val vodPic: String,
    val routeName: String,
    val episodeName: String,
    val episodeIndex: Int,
    val totalEpisodes: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

data class SearchSuggestion(
    val title: String,
    val typeLabel: String = "", // "电影" / "剧集" / "动漫"
    val year: String = "",
    val posterUrl: String = ""
)

enum class PlayerKernel(val label: String) {
    EXO("ExoPlayer"),
    MPV("MPV")
}

enum class DecodeMode(val label: String, val shortLabel: String) {
    HARDWARE("硬解", "硬解"),
    SOFTWARE("软解", "软解")
}

enum class VideoScaleMode(val label: String) {
    FIT("完整"),
    FILL("拉伸"),
    ZOOM("裁剪")
}

data class AppSettings(
    val defaultKernel: PlayerKernel = PlayerKernel.EXO,
    val defaultDecode: DecodeMode = DecodeMode.HARDWARE,
    val defaultScale: VideoScaleMode = VideoScaleMode.FIT,
    val enablePublicCover: Boolean = true,
    val customTmdbKey: String = ""
)

data class ResolvedPlaySource(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val parse: Int = 0
)

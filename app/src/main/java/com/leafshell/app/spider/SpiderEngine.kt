package com.leafshell.app.spider

import android.content.Context
import com.github.catvod.crawler.Spider
import com.github.catvod.spider.Init
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.leafshell.app.data.CategoryTab
import com.leafshell.app.data.FilterGroup
import com.leafshell.app.data.FilterOption
import com.leafshell.app.data.ResolvedPlaySource
import com.leafshell.app.data.ShellConfig
import com.leafshell.app.data.SiteConfig
import com.leafshell.app.data.VodItem
import dalvik.system.DexClassLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class HomePayload(
    val categories: List<CategoryTab> = emptyList(),
    val filters: Map<String, List<FilterGroup>> = emptyMap(),
    val videos: List<VodItem> = emptyList()
)

/**
 * Universal Spider runtime for XYCinema103, PG, ZX, and standard CatVod/FongMi JARs.
 */
object SpiderEngine {
    private val loaders = ConcurrentHashMap<String, DexClassLoader>()
    private val spiders = ConcurrentHashMap<String, Spider>()
    @Volatile
    private var activeConfig: ShellConfig = ShellConfig()

    fun setConfig(config: ShellConfig) {
        if (activeConfig.localJarPath != config.localJarPath) {
            spiders.values.forEach { runCatching { it.destroy() } }
            spiders.clear()
            loaders.clear()
        }
        activeConfig = config
        LocalProxyServer.ensureStarted()
    }

    private fun getLoader(context: Context, jarPath: String): DexClassLoader? {
        if (jarPath.isBlank()) return null
        val file = File(jarPath)
        if (!file.exists()) return null
        return loaders.getOrPut(jarPath) {
            val optDir = File(context.codeCacheDir, "spider_opt").apply { mkdirs() }
            DexClassLoader(jarPath, optDir.absolutePath, null, context.classLoader)
        }
    }

    private fun getSpider(context: Context, site: SiteConfig): Spider? {
        val cacheKey = "${site.key}|${site.api}|${site.ext}"
        spiders[cacheKey]?.let { return it }

        val jarPath = activeConfig.localJarPath
        val loader = getLoader(context, jarPath) ?: return null
        val simpleName = site.api.removePrefix("csp_").trim()
        val fqcn = if (simpleName.contains('.')) simpleName else "com.github.catvod.spider.$simpleName"

        return runCatching {
            // Invoke jar's own Init.init(context) if present inside the JAR
            runCatching {
                val initCls = loader.loadClass("com.github.catvod.spider.Init")
                val m = initCls.getMethod("init", Context::class.java)
                m.invoke(null, context.applicationContext)
            }
            Init.init(context.applicationContext)
            val cls = loader.loadClass(fqcn)
            val instance = cls.getDeclaredConstructor().newInstance() as Spider
            instance.siteKey = site.key
            if (site.ext.isNotBlank()) {
                instance.init(context.applicationContext, site.ext)
            } else {
                instance.init(context.applicationContext)
            }
            spiders[cacheKey] = instance
            instance
        }.getOrNull()
    }

    fun dispatchProxy(params: Map<String, String>): Array<Any>? {
        val target = params["do"].orEmpty()
        for ((_, spider) in spiders) {
            val name = spider.javaClass.simpleName
            if (target.isBlank() || name.equals(target, true) || spider.siteKey.equals(target, true)) {
                val res = runCatching { spider.proxy(params) }.getOrNull()
                if (res != null) return res
            }
        }
        return null
    }

    suspend fun loadHome(context: Context, site: SiteConfig): HomePayload = withContext(Dispatchers.IO) {
        val spider = getSpider(context, site) ?: return@withContext HomePayload()
        val raw = runCatching { spider.homeContent(true) }.getOrDefault("")
        if (raw.isBlank()) return@withContext HomePayload()
        parseHomeJson(raw, site)
    }

    suspend fun loadCategory(
        context: Context,
        site: SiteConfig,
        tid: String,
        page: Int,
        filters: HashMap<String, String>
    ): List<VodItem> = withContext(Dispatchers.IO) {
        val spider = getSpider(context, site) ?: return@withContext emptyList()
        val raw = runCatching { spider.categoryContent(tid, page.toString(), filters.isNotEmpty(), filters) }.getOrDefault("")
        parseVodList(raw, site)
    }

    suspend fun loadDetail(context: Context, site: SiteConfig, vodId: String): VodItem? = withContext(Dispatchers.IO) {
        val spider = getSpider(context, site) ?: return@withContext null
        val raw = runCatching { spider.detailContent(listOf(vodId)) }.getOrDefault("")
        parseVodList(raw, site).firstOrNull()
    }

    suspend fun searchSite(context: Context, site: SiteConfig, keyword: String): List<VodItem> = withContext(Dispatchers.IO) {
        val spider = getSpider(context, site) ?: return@withContext emptyList()
        val raw = runCatching { spider.searchContent(keyword, false) }.getOrDefault("")
        parseVodList(raw, site)
    }

    suspend fun resolvePlay(context: Context, site: SiteConfig, flag: String, id: String): ResolvedPlaySource? = withContext(Dispatchers.IO) {
        val spider = getSpider(context, site) ?: return@withContext null
        val raw = runCatching { spider.playerContent(flag, id, emptyList()) }.getOrDefault("")
        if (raw.isBlank()) return@withContext null
        runCatching {
            val obj = JsonParser.parseString(raw).asJsonObject
            val url = obj.get("url")?.asString.orEmpty()
            if (url.isBlank()) return@runCatching null
            val headers = LinkedHashMap<String, String>()
            val headerEl = obj.get("header")
            if (headerEl != null && headerEl.isJsonObject) {
                for ((k, v) in headerEl.asJsonObject.entrySet()) {
                    if (v.isJsonPrimitive) headers[k] = v.asString
                }
            } else if (headerEl != null && headerEl.isJsonPrimitive && headerEl.asString.startsWith("{")) {
                runCatching {
                    for ((k, v) in JsonParser.parseString(headerEl.asString).asJsonObject.entrySet()) {
                        if (v.isJsonPrimitive) headers[k] = v.asString
                    }
                }
            }
            ResolvedPlaySource(url = url, headers = headers, parse = obj.get("parse")?.asInt ?: 0)
        }.getOrNull()
    }

    private fun parseHomeJson(raw: String, site: SiteConfig): HomePayload {
        return runCatching {
            val root = JsonParser.parseString(raw).asJsonObject
            val cats = mutableListOf<CategoryTab>()
            root.getAsJsonArray("class")?.forEach { el ->
                val o = el.asJsonObject
                val id = o.get("type_id")?.asString.orEmpty()
                val name = o.get("type_name")?.asString.orEmpty()
                if (id.isNotBlank() && name.isNotBlank()) cats.add(CategoryTab(id, name))
            }
            val filterMap = LinkedHashMap<String, List<FilterGroup>>()
            root.getAsJsonObject("filters")?.entrySet()?.forEach { (tid, arrEl) ->
                if (!arrEl.isJsonArray) return@forEach
                val groups = arrEl.asJsonArray.mapNotNull { gEl ->
                    val g = gEl.asJsonObject
                    val key = g.get("key")?.asString.orEmpty()
                    val name = g.get("name")?.asString.orEmpty()
                    val vals = g.getAsJsonArray("value")?.mapNotNull { vEl ->
                        val v = vEl.asJsonObject
                        val vn = v.get("n")?.asString.orEmpty()
                        val vv = v.get("v")?.asString.orEmpty()
                        if (vn.isBlank()) null else FilterOption(vn, vv)
                    }.orEmpty()
                    if (key.isBlank() || vals.isEmpty()) null else FilterGroup(key, name, vals)
                }
                filterMap[tid] = groups
            }
            val videos = parseVodArray(root, site)
            HomePayload(categories = cats, filters = filterMap, videos = videos)
        }.getOrDefault(HomePayload())
    }

    private fun parseVodList(raw: String, site: SiteConfig): List<VodItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val root = JsonParser.parseString(raw).asJsonObject
            parseVodArray(root, site)
        }.getOrDefault(emptyList())
    }

    private fun parseVodArray(root: JsonObject, site: SiteConfig): List<VodItem> {
        val arr = root.getAsJsonArray("list") ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.get("vod_id")?.asString.orEmpty()
            val name = o.get("vod_name")?.asString.orEmpty()
            if (id.isBlank() && name.isBlank()) return@mapNotNull null
            val remarks = o.get("vod_remarks")?.asString.orEmpty()
            val ratingMatch = Regex("""(\d\.\d)""").find(remarks)?.groupValues?.getOrNull(1).orEmpty()
            VodItem(
                vodId = id,
                vodName = name,
                vodPic = o.get("vod_pic")?.asString.orEmpty(),
                vodRemarks = remarks,
                vodYear = o.get("vod_year")?.asString.orEmpty(),
                vodArea = o.get("vod_area")?.asString.orEmpty(),
                vodTag = o.get("vod_class")?.asString.orEmpty().ifBlank { o.get("type_name")?.asString.orEmpty() },
                vodContent = o.get("vod_content")?.asString.orEmpty(),
                vodActor = o.get("vod_actor")?.asString.orEmpty(),
                vodDirector = o.get("vod_director")?.asString.orEmpty(),
                vodPlayFrom = o.get("vod_play_from")?.asString.orEmpty(),
                vodPlayUrl = o.get("vod_play_url")?.asString.orEmpty(),
                siteKey = site.key,
                siteName = site.name,
                rating = ratingMatch
            )
        }
    }
}

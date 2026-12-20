package com.leafshell.app.spider

import android.content.Context
import android.net.Uri
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.leafshell.app.data.ShellConfig
import com.leafshell.app.data.SiteConfig
import dalvik.system.DexFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Parses remote/local TVBox JSON configs AND auto-detects standalone XYCinema103 / PG / ZX JAR files.
 */
object JarConfigParser {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun importRemote(context: Context, rawUrl: String): ShellConfig = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        require(url.startsWith("http://") || url.startsWith("https://")) { "请输入有效的 http/https 配置链接" }
        val req = Request.Builder().url(url).header("User-Agent", "okhttp/4.12.0").build()
        val body = client.newCall(req).execute().use { resp ->
            require(resp.isSuccessful) { "拉取配置失败: HTTP ${resp.code}" }
            resp.body?.string().orEmpty()
        }
        parseConfigJson(context, body, baseUrl = url, sourceLabel = url, sourceType = "remote")
    }

    suspend fun importLocalJson(context: Context, uri: Uri, displayName: String): ShellConfig = withContext(Dispatchers.IO) {
        val body = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        require(body.isNotBlank()) { "所选 JSON 文件为空" }
        parseConfigJson(context, body, baseUrl = "", sourceLabel = displayName, sourceType = "local_json")
    }

    suspend fun importLocalJar(context: Context, uri: Uri, displayName: String): ShellConfig = withContext(Dispatchers.IO) {
        val jarFile = File(context.filesDir, "imported_spider.jar")
        context.contentResolver.openInputStream(uri)?.use { input ->
            jarFile.outputStream().use { output -> input.copyTo(output) }
        } ?: error("无法读取所选 JAR 文件")
        jarFile.setReadOnly()
        val (profile, sites) = scanJarForSpiders(jarFile)
        ShellConfig(
            sourceLabel = displayName,
            sourceType = "local_jar",
            localJarPath = jarFile.absolutePath,
            jarProfile = profile,
            sites = sites
        )
    }

    private fun parseConfigJson(
        context: Context,
        rawText: String,
        baseUrl: String,
        sourceLabel: String,
        sourceType: String
    ): ShellConfig {
        val clean = stripJsonComments(rawText)
        val root = JsonParser.parseString(clean).asJsonObject
        val rawSpider = root.get("spider")?.asString.orEmpty()
        val spiderUrl = resolveSpiderUrl(rawSpider.substringBefore(";"), baseUrl)
        val localJar = if (spiderUrl.startsWith("http")) downloadJar(context, spiderUrl) else ""

        val sites = mutableListOf<SiteConfig>()
        val arr = root.getAsJsonArray("sites")
        if (arr != null) {
            for (el in arr) {
                val obj = el.asJsonObject
                val key = obj.get("key")?.asString.orEmpty()
                val name = obj.get("name")?.asString.orEmpty().ifBlank { key }
                val api = obj.get("api")?.asString.orEmpty()
                if (key.isBlank() || api.isBlank()) continue
                val ext = extractExtString(obj.get("ext"))
                val siteJar = obj.get("jar")?.asString.orEmpty().substringBefore(";")
                sites.add(
                    SiteConfig(
                        key = key,
                        name = name,
                        api = api,
                        type = obj.get("type")?.asInt ?: 3,
                        searchable = obj.get("searchable")?.asInt ?: 1,
                        quickSearch = obj.get("quickSearch")?.asInt ?: 1,
                        filterable = obj.get("filterable")?.asInt ?: 1,
                        ext = ext,
                        jar = resolveSpiderUrl(siteJar, baseUrl)
                    )
                )
            }
        }
        val profile = detectProfile(sites, localJar)
        return ShellConfig(
            sourceLabel = sourceLabel,
            sourceType = sourceType,
            spiderUrl = spiderUrl,
            localJarPath = localJar,
            jarProfile = profile,
            sites = sites
        )
    }

    private fun downloadJar(context: Context, url: String): String {
        return runCatching {
            val jarFile = File(context.filesDir, "remote_spider.jar")
            if (jarFile.exists()) jarFile.setWritable(true)
            val req = Request.Builder().url(url).header("User-Agent", "okhttp/4.12.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                resp.body?.byteStream()?.use { input ->
                    jarFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            jarFile.setReadOnly()
            jarFile.absolutePath
        }.getOrDefault("")
    }

    @Suppress("DEPRECATION")
    private fun scanJarForSpiders(jarFile: File): Pair<String, List<SiteConfig>> {
        val spiderClasses = mutableListOf<String>()
        runCatching {
            val dex = DexFile(jarFile)
            val entries = dex.entries()
            while (entries.hasMoreElements()) {
                val cls = entries.nextElement()
                if (cls.startsWith("com.github.catvod.spider.") && !cls.contains("$")) {
                    val simple = cls.substringAfterLast('.')
                    if (simple !in setOf("Init", "Proxy", "Merge", "Spider")) {
                        spiderClasses.add(simple)
                    }
                }
            }
            dex.close()
        }

        val hasXy = spiderClasses.any { it.equals("XYCinema", true) || it.startsWith("XY", true) }
        val hasPg = spiderClasses.any { it.contains("PG", true) || it.equals("PushAgent", true) || it.equals("Ali", true) }
        val hasZx = spiderClasses.any { it.contains("ZX", true) || it.contains("ZhenXin", true) }

        val profile = when {
            hasXy -> "XYCinema"
            hasPg -> "PG"
            hasZx -> "ZX"
            else -> "Generic"
        }

        val sites = mutableListOf<SiteConfig>()
        if (hasXy) {
            sites.add(SiteConfig("xy_douban", "豆瓣精选", "csp_XYCinema", ext = "douban"))
            sites.add(SiteConfig("xy_config", "配置中心", "csp_XYCinema", searchable = 0, ext = "peizhi"))
            sites.add(SiteConfig("xy_quark", "夸克网盘", "csp_XYCinema", ext = "quark"))
            sites.add(SiteConfig("xy_baidu", "百度网盘", "csp_XYCinema", ext = "baidu"))
            sites.add(SiteConfig("xy_xunlei", "迅雷云盘", "csp_XYCinema", ext = "xunlei"))
            sites.add(SiteConfig("xy_uc", "UC无限", "csp_XYCinema", ext = "uc"))
        } else {
            for (simple in spiderClasses.sorted()) {
                val api = "csp_$simple"
                val label = when {
                    simple.contains("Douban", true) -> "豆瓣推荐"
                    simple.contains("Config", true) -> "配置中心"
                    simple.contains("Quark", true) -> "夸克网盘"
                    simple.contains("Baidu", true) -> "百度网盘"
                    simple.contains("UC", true) -> "UC网盘"
                    simple.contains("Ali", true) -> "阿里云盘"
                    simple.contains("Xunlei", true) -> "迅雷云盘"
                    else -> simple
                }
                sites.add(SiteConfig(key = simple.lowercase(), name = label, api = api))
            }
        }
        return profile to sites
    }

    private fun detectProfile(sites: List<SiteConfig>, jarPath: String): String {
        val apis = sites.joinToString(" ") { it.api }
        return when {
            apis.contains("XYCinema", true) -> "XYCinema"
            apis.contains("PushAgent", true) || apis.contains("PG", true) -> "PG"
            apis.contains("ZX", true) -> "ZX"
            jarPath.isNotBlank() -> "Generic"
            else -> "JSON"
        }
    }

    private fun extractExtString(el: JsonElement?): String {
        if (el == null || el.isJsonNull) return ""
        return if (el.isJsonPrimitive) el.asString else el.toString()
    }

    private fun resolveSpiderUrl(raw: String, baseUrl: String): String {
        if (raw.isBlank() || raw.startsWith("http://") || raw.startsWith("https://")) return raw
        if (baseUrl.isBlank()) return raw
        val dir = baseUrl.substringBeforeLast('/') + "/"
        return dir + raw.removePrefix("./")
    }

    private fun stripJsonComments(text: String): String {
        val sb = StringBuilder(text.length)
        var inString = false
        var escape = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                sb.append(c)
                if (escape) escape = false
                else if (c == '\\') escape = true
                else if (c == '"') inString = false
                i++
            } else {
                if (c == '"') {
                    inString = true
                    sb.append(c)
                    i++
                } else if (c == '/' && i + 1 < text.length && text[i + 1] == '/') {
                    while (i < text.length && text[i] != '\n') i++
                } else if (c == '/' && i + 1 < text.length && text[i + 1] == '*') {
                    i += 2
                    while (i + 1 < text.length && !(text[i] == '*' && text[i + 1] == '/')) i++
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }
}

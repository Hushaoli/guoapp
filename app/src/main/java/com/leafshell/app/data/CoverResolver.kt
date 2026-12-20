package com.leafshell.app.data

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CoverInfo(
    val posterUrl: String = "",
    val rating: String = "",
    val year: String = ""
)

/**
 * Built-in public cover & IMDb/Douban metadata resolver.
 * Preserves valid spider covers (including https://, http://, and data:image/...;base64, icons),
 * and fills missing/placeholder covers using public IMDb suggestion & Douban endpoints.
 */
object CoverResolver {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, CoverInfo>()

    fun isValidDirectCover(pic: String?): Boolean {
        if (pic.isNullOrBlank()) return false
        val t = pic.trim()
        if (t.startsWith("data:image/", ignoreCase = true)) return true
        if (!(t.startsWith("http://") || t.startsWith("https://"))) return false
        val low = t.lowercase()
        return !low.contains("placeholder") && !low.contains("default_cover") && !low.endsWith("/null")
    }

    fun cleanTitleForQuery(rawTitle: String): String {
        return rawTitle
            .replace(Regex("""【.*?】|\[.*?]|\(.*?\)|（.*?）"""), " ")
            .replace(Regex("""更新至.*|第\d+[季部集期].*|4K|1080P|2160P|HDR|HEVC|H265|H264|高码率""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    suspend fun resolve(title: String, existingPic: String, enabled: Boolean): CoverInfo = withContext(Dispatchers.IO) {
        if (isValidDirectCover(existingPic) || !enabled) {
            return@withContext CoverInfo(posterUrl = existingPic)
        }
        val query = cleanTitleForQuery(title)
        if (query.isBlank()) return@withContext CoverInfo()
        cache[query]?.let { return@withContext it }

        // 1. Try public Douban suggest (best for Chinese titles)
        val douban = queryDouban(query)
        if (douban.posterUrl.isNotBlank()) {
            cache[query] = douban
            return@withContext douban
        }

        // 2. Fallback to public IMDb suggestion API (no API key required)
        val imdb = queryImdb(query)
        cache[query] = imdb
        imdb
    }

    private fun queryDouban(query: String): CoverInfo {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://movie.douban.com/j/subject_suggest?q=$encoded")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .header("Referer", "https://movie.douban.com/")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use CoverInfo()
                val body = resp.body?.string().orEmpty()
                val arr = JsonParser.parseString(body).asJsonArray
                if (arr.size() == 0) return@use CoverInfo()
                val obj = arr[0].asJsonObject
                val img = obj.get("img")?.asString.orEmpty()
                val year = obj.get("year")?.asString.orEmpty()
                CoverInfo(posterUrl = img, year = year)
            }
        }.getOrDefault(CoverInfo())
    }

    private fun queryImdb(query: String): CoverInfo {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val firstChar = query.firstOrNull()?.lowercaseChar()?.takeIf { it in 'a'..'z' || it in '0'..'9' } ?: 'x'
            val req = Request.Builder()
                .url("https://v2.sg.media-imdb.com/suggestion/$firstChar/$encoded.json")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use CoverInfo()
                val body = resp.body?.string().orEmpty()
                val root = JsonParser.parseString(body).asJsonObject
                val list = root.getAsJsonArray("d") ?: return@use CoverInfo()
                for (el in list) {
                    val obj = el.asJsonObject
                    val img = obj.getAsJsonObject("i")?.get("imageUrl")?.asString.orEmpty()
                    if (img.isNotBlank()) {
                        val year = obj.get("y")?.asString.orEmpty()
                        return@use CoverInfo(posterUrl = img, year = year)
                    }
                }
                CoverInfo()
            }
        }.getOrDefault(CoverInfo())
    }
}

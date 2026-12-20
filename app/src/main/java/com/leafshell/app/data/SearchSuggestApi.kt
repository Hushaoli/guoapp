package com.leafshell.app.data

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Provides Arcane-style live search suggestions with type labels ("电影" / "剧集").
 */
object SearchSuggestApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun suggest(query: String): List<SearchSuggestion> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()

        val result = mutableListOf<SearchSuggestion>()
        // 1. Douban suggest (rich Chinese movie/TV titles + type)
        runCatching {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val req = Request.Builder()
                .url("https://movie.douban.com/j/subject_suggest?q=$encoded")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .header("Referer", "https://movie.douban.com/")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JsonParser.parseString(resp.body?.string().orEmpty()).asJsonArray
                for (el in arr) {
                    val obj = el.asJsonObject
                    val title = obj.get("title")?.asString.orEmpty()
                    if (title.isBlank()) continue
                    val rawType = obj.get("type")?.asString.orEmpty()
                    val episode = obj.get("episode")?.asString.orEmpty()
                    val typeLabel = when {
                        episode.isNotBlank() || rawType.equals("tv", true) -> "剧集"
                        rawType.equals("movie", true) -> "电影"
                        else -> ""
                    }
                    result.add(
                        SearchSuggestion(
                            title = title,
                            typeLabel = typeLabel,
                            year = obj.get("year")?.asString.orEmpty(),
                            posterUrl = obj.get("img")?.asString.orEmpty()
                        )
                    )
                }
            }
        }

        // 2. Fallback to IMDb suggest if Douban returned empty
        if (result.isEmpty()) {
            runCatching {
                val encoded = URLEncoder.encode(q, "UTF-8")
                val first = q.firstOrNull()?.lowercaseChar()?.takeIf { it in 'a'..'z' || it in '0'..'9' } ?: 'x'
                val req = Request.Builder()
                    .url("https://v2.sg.media-imdb.com/suggestion/$first/$encoded.json")
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val list = JsonParser.parseString(resp.body?.string().orEmpty())
                        .asJsonObject.getAsJsonArray("d") ?: return@use
                    for (el in list) {
                        val obj = el.asJsonObject
                        val title = obj.get("l")?.asString.orEmpty()
                        if (title.isBlank()) continue
                        val qid = obj.get("qid")?.asString.orEmpty()
                        val typeLabel = when {
                            qid.contains("tv", true) -> "剧集"
                            qid.contains("movie", true) -> "电影"
                            else -> ""
                        }
                        result.add(
                            SearchSuggestion(
                                title = title,
                                typeLabel = typeLabel,
                                year = obj.get("y")?.asString.orEmpty(),
                                posterUrl = obj.getAsJsonObject("i")?.get("imageUrl")?.asString.orEmpty()
                            )
                        )
                    }
                }
            }
        }
        result.distinctBy { it.title }.take(10)
    }
}

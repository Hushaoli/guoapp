package com.leafshell.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class PrefsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("leaf_shell_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadConfig(): ShellConfig {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return ShellConfig()
        return runCatching { gson.fromJson(raw, ShellConfig::class.java) }.getOrNull() ?: ShellConfig()
    }

    fun saveConfig(config: ShellConfig) {
        prefs.edit().putString(KEY_CONFIG, gson.toJson(config)).apply()
    }

    fun clearConfig() {
        prefs.edit().remove(KEY_CONFIG).apply()
    }

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { gson.fromJson(raw, AppSettings::class.java) }.getOrNull() ?: AppSettings()
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, gson.toJson(settings)).apply()
    }

    fun loadHistory(): List<HistoryItem> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        val type = object : TypeToken<List<HistoryItem>>() {}.type
        return runCatching { gson.fromJson<List<HistoryItem>>(raw, type) }.getOrNull().orEmpty()
    }

    fun upsertHistory(item: HistoryItem) {
        val list = loadHistory().toMutableList()
        list.removeAll { it.siteKey == item.siteKey && it.vodId == item.vodId }
        list.add(0, item.copy(updatedAt = System.currentTimeMillis()))
        val trimmed = list.take(40)
        prefs.edit().putString(KEY_HISTORY, gson.toJson(trimmed)).apply()
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun loadSearchHistory(): List<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, null) ?: return emptyList()
        val type = object : TypeToken<List<String>>() {}.type
        return runCatching { gson.fromJson<List<String>>(raw, type) }.getOrNull().orEmpty()
    }

    fun addSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val list = loadSearchHistory().toMutableList()
        list.remove(clean)
        list.add(0, clean)
        prefs.edit().putString(KEY_SEARCH_HISTORY, gson.toJson(list.take(20))).apply()
    }

    fun clearSearchHistory() {
        prefs.edit().remove(KEY_SEARCH_HISTORY).apply()
    }

    companion object {
        private const val KEY_CONFIG = "shell_config_v1"
        private const val KEY_SETTINGS = "app_settings_v1"
        private const val KEY_HISTORY = "watch_history_v1"
        private const val KEY_SEARCH_HISTORY = "search_history_v1"
    }
}

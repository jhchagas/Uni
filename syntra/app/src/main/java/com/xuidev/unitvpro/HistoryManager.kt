package com.xuidev.unitvpro

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

enum class ContentType { LIVE, VOD, SERIES }

data class HistoryItem(
    val id: Int,
    val name: String,
    val icon: String?,
    val type: ContentType,
    val timestamp: Long = System.currentTimeMillis(),
    val container: String? = null,
    val categoryId: String? = null
)

object HistoryManager {
    private const val PREFS_NAME = "APP_HISTORY_PREFS"
    private const val KEY_HISTORY = "history_list"
    private const val KEY_FAVORITES = "favorites_list"
    private const val MAX_HISTORY = 50

    fun addToHistory(context: Context, item: HistoryItem) {
        val history = getHistory(context).toMutableList()
        history.removeAll { it.id == item.id && it.type == item.type }
        history.add(0, item)
        if (history.size > MAX_HISTORY) history.removeAt(history.size - 1)
        saveList(context, KEY_HISTORY, history)
    }

    fun getHistory(context: Context): List<HistoryItem> {
        return getList(context, KEY_HISTORY)
    }

    fun toggleFavorite(context: Context, item: HistoryItem) {
        val favorites = getFavorites(context).toMutableList()
        val existing = favorites.find { it.id == item.id && it.type == item.type }
        if (existing != null) {
            favorites.remove(existing)
        } else {
            favorites.add(0, item)
        }
        saveList(context, KEY_FAVORITES, favorites)
    }

    fun isFavorite(context: Context, id: Int, type: ContentType): Boolean {
        return getFavorites(context).any { it.id == id && it.type == type }
    }

    fun getFavorites(context: Context): List<HistoryItem> {
        return getList(context, KEY_FAVORITES)
    }

    fun clearHistory(context: Context) {
        saveList(context, KEY_HISTORY, emptyList<HistoryItem>())
    }

    fun clearAllSessionData(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun saveList(context: Context, key: String, list: List<HistoryItem>) {
        val json = Gson().toJson(list)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(key, json).apply()
    }

    private fun getList(context: Context, key: String): List<HistoryItem> {
        val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(key, null) ?: return emptyList()
        val type = object : TypeToken<List<HistoryItem>>() {}.type
        return Gson().fromJson(json, type)
    }
}

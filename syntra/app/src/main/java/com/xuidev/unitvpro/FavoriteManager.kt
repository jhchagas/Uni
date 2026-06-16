package com.xuidev.unitvpro

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object FavoriteManager {
    private const val PREF_NAME = "FAVORITES_PREFS"
    private const val KEY_FAVORITES = "favorite_channels"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun isFavorite(context: Context, streamId: Int): Boolean {
        val favorites = getFavorites(context)
        return favorites.contains(streamId)
    }

    fun toggleFavorite(context: Context, streamId: Int) {
        val favorites = getFavorites(context).toMutableSet()
        if (favorites.contains(streamId)) {
            favorites.remove(streamId)
        } else {
            favorites.add(streamId)
        }
        saveFavorites(context, favorites)
    }

    private fun getFavorites(context: Context): Set<Int> {
        val json = getPrefs(context).getString(KEY_FAVORITES, "[]")
        val type = object : TypeToken<Set<Int>>() {}.type
        return Gson().fromJson(json, type) ?: emptySet()
    }

    private fun saveFavorites(context: Context, favorites: Set<Int>) {
        val json = Gson().toJson(favorites)
        getPrefs(context).edit().putString(KEY_FAVORITES, json).apply()
    }

    fun getFavoriteChannels(context: Context, allChannels: List<LiveStream>): List<LiveStream> {
        val favorites = getFavorites(context)
        return allChannels.filter { favorites.contains(it.streamId) }
    }

    fun clearAll(context: Context) {
        getPrefs(context).edit().clear().apply()
    }
}

package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ColorPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.clipothequePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "clipotheque_prefs",
)

data class CachedAppearance(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val colorPalette: ColorPalette = ColorPalette.CORAIL,
    val viewMode: VideoViewMode = VideoViewMode.CARDS,
)

class LocalPreferencesStore(private val context: Context) {
    private val dataStore = context.applicationContext.clipothequePrefsDataStore

    val appearance: Flow<CachedAppearance> = dataStore.data.map { prefs ->
        CachedAppearance(
            themeMode = ThemeMode.fromRaw(prefs[KEY_THEME_MODE]),
            colorPalette = ColorPalette.fromRaw(prefs[KEY_COLOR_PALETTE]),
            viewMode = VideoViewMode.fromRaw(prefs[KEY_VIEW_MODE]),
        )
    }

    val recentSearches: Flow<List<String>> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_RECENT_SEARCHES].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split(SEARCH_DELIMITER).filter { it.isNotBlank() }.take(8)
    }

    val categoriesSeeded: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_CATEGORIES_SEEDED] ?: false
    }

    suspend fun markCategoriesSeeded() {
        dataStore.edit { prefs ->
            prefs[KEY_CATEGORIES_SEEDED] = true
        }
    }

    suspend fun saveAppearance(
        themeMode: ThemeMode,
        colorPalette: ColorPalette,
        viewMode: VideoViewMode,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = themeMode.name
            prefs[KEY_COLOR_PALETTE] = colorPalette.name
            prefs[KEY_VIEW_MODE] = viewMode.name
        }
    }

    suspend fun addRecentSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_RECENT_SEARCHES].orEmpty()
                .split(SEARCH_DELIMITER)
                .filter { it.isNotBlank() && !it.equals(cleaned, ignoreCase = true) }
            val updated = (listOf(cleaned) + current).take(8)
            prefs[KEY_RECENT_SEARCHES] = updated.joinToString(SEARCH_DELIMITER)
        }
    }

    suspend fun removeRecentSearch(query: String) {
        dataStore.edit { prefs ->
            val updated = prefs[KEY_RECENT_SEARCHES].orEmpty()
                .split(SEARCH_DELIMITER)
                .filter { it.isNotBlank() && !it.equals(query, ignoreCase = true) }
            prefs[KEY_RECENT_SEARCHES] = updated.joinToString(SEARCH_DELIMITER)
        }
    }

    suspend fun clearRecentSearches() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_RECENT_SEARCHES)
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_COLOR_PALETTE = stringPreferencesKey("color_palette")
        val KEY_VIEW_MODE = stringPreferencesKey("view_mode")
        val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val KEY_CATEGORIES_SEEDED = booleanPreferencesKey("categories_seeded_v1")
        const val SEARCH_DELIMITER = "\u001F"
    }
}

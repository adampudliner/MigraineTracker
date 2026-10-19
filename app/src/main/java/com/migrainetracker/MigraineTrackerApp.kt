package com.migrainetracker

import android.app.Application
import android.content.Context
import com.migrainetracker.data.AppDatabase
import com.migrainetracker.data.EpisodeRepository

class MigraineTrackerApp : Application() {
    val repository: EpisodeRepository by lazy { EpisodeRepository(AppDatabase.create(this).episodeDao()) }

    val prefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }

    var blockScreenshots: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_SCREENSHOTS, true)
        set(value) = prefs.edit().putBoolean(KEY_BLOCK_SCREENSHOTS, value).apply()

    companion object {
        private const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
    }
}

package com.migrainetracker

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.migrainetracker.data.AppDatabase
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeRepository
import com.migrainetracker.data.EpisodeUpdate
import com.migrainetracker.export.BackupCodec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ProgressionDatabaseTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val start = 1_760_000_000_000L
    private val episode = Episode(
        startTime = start, severity = 4, locations = listOf("left_eye"),
        updates = listOf(EpisodeUpdate(start + 60_000, 7, listOf("right_temple"), "Pain moved")),
    )

    private inline fun <T> withDatabase(block: (AppDatabase) -> T): T {
        val db = AppDatabase.create(context)
        return try { block(db) } finally { db.close() }
    }

    @Before
    fun cleanDatabase() {
        context.deleteDatabase("episodes.db")
    }

    private fun createLegacyDatabase(version: Int) {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name("episodes.db")
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""CREATE TABLE episodes (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL,
                            startTime INTEGER NOT NULL, endTime INTEGER, severity INTEGER NOT NULL,
                            triggers TEXT NOT NULL, locations TEXT NOT NULL, treatments TEXT NOT NULL,
                            relief TEXT, notes TEXT NOT NULL)""")
                        db.execSQL("CREATE INDEX index_episodes_startTime ON episodes (startTime)")
                        val locations = if (version == 1) """["top_head"]""" else """["left_top_head"]"""
                        db.execSQL(
                            "INSERT INTO episodes VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any?>(42L, "MIGRAINE", start, start + 120_000, 8, """["Stress"]""", locations, "[]", null, "Keep this"),
                        )
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build(),
        )
        helper.writableDatabase
        helper.close()
    }

    @Test
    fun versionTwoMigratesWithoutLosingHistory() = runBlocking {
        createLegacyDatabase(2)
        withDatabase { db ->
            val old = db.episodeDao().getById(42)!!
            assertEquals(8, old.severity)
            assertEquals("Keep this", old.notes)
            assertEquals(listOf("left_top_head"), old.locations)
            assertEquals(emptyList<EpisodeUpdate>(), old.updates)
            val update = episode.updates.single()
            EpisodeRepository(db.episodeDao()).save(old.copy(updates = listOf(update)))
            assertEquals(listOf(update), db.episodeDao().getById(42)!!.updates)
        }
    }

    @Test
    fun versionOneMigratesThroughBothSteps() = runBlocking {
        createLegacyDatabase(1)
        withDatabase { db ->
            val old = db.episodeDao().getById(42)!!
            assertEquals(listOf("right_top_head", "left_top_head"), old.locations)
            assertTrue(old.updates.isEmpty())
        }
    }

    @Test
    fun updatesPersistAcrossReopenAndSurviveBackupRestore() = runBlocking {
        var id = 0L
        withDatabase { db -> id = EpisodeRepository(db.episodeDao()).save(episode) }
        withDatabase { db ->
            val repo = EpisodeRepository(db.episodeDao())
            val stored = repo.get(id)!!
            assertEquals(episode.copy(id = id), stored)
            val pw = "round-trip".toCharArray()
            val backup = BackupCodec.decode(BackupCodec.encode(repo.getAll(), pw), pw)
            repo.deleteAll()
            assertEquals(1, repo.import(backup.episodes, replace = true).added)
            assertEquals(episode.updates, repo.getAll().single().updates)
            val ended = repo.getAll().single().copy(endTime = start + 120_000)
            repo.save(ended)
            assertEquals(episode.updates, repo.getAll().single().updates)
            repo.save(ended.copy(updates = emptyList()))
            assertTrue(repo.getAll().single().updates.isEmpty())
        }
    }

    @Test
    fun importUpgradesNestedLocationsAndValidatesBeforeReplacingData() = runBlocking {
        withDatabase { db ->
            val repo = EpisodeRepository(db.episodeDao())
            val legacy = episode.copy(updates = listOf(episode.updates.single().copy(locations = listOf("top_head"))))
            repo.import(listOf(legacy), replace = true)
            assertEquals(listOf("right_top_head", "left_top_head"), repo.getAll().single().updates.single().locations)
            try {
                repo.import(listOf(episode.copy(endTime = start)), replace = true)
                fail("Invalid update should prevent replacement")
            } catch (_: IllegalArgumentException) {
                assertEquals(1, repo.getAll().size)
            }
        }
    }
}

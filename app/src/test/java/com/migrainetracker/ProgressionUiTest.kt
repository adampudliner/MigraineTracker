package com.migrainetracker

import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import com.migrainetracker.data.AppDatabase
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeRepository
import com.migrainetracker.data.EpisodeUpdate
import com.migrainetracker.ui.editor.EditorViewModel
import com.migrainetracker.ui.editor.EpisodeEditorScreen
import com.migrainetracker.ui.editor.EpisodeProgression
import com.migrainetracker.ui.editor.UpdateDialog
import com.migrainetracker.ui.theme.AppTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgressionUiTest {
    @get:Rule val compose = createComposeRule()
    private val start = System.currentTimeMillis() - 3_600_000L
    private val episode = Episode(startTime = start, severity = 5, locations = listOf("left_eye"))

    @Test
    fun addUpdateUsingSeveritySliderAndInteractiveMap() {
        var current by mutableStateOf(episode)
        compose.setContent {
            AppTheme {
                var show by remember { mutableStateOf(false) }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    EpisodeProgression(current, onAdd = { show = true }, onEdit = {}, onDelete = {})
                }
                if (show) {
                    UpdateDialog(
                        EpisodeUpdate(start + 60_000, 5), current, null,
                        onDismiss = { show = false },
                        onConfirm = { current = current.copy(updates = listOf(it)); show = false },
                    )
                }
            }
        }
        compose.onNodeWithText("Add update").performScrollTo().performClick()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        compose.onNodeWithContentDescription("Front view of head, neck and back").performScrollTo().performTouchInput {
            val scale = min(width / 100f, height / 170f)
            click(Offset((width - 100 * scale) / 2 + 32 * scale, (height - 170 * scale) / 2 + 25 * scale))
        }
        compose.onNodeWithText("Update notes").performScrollTo().performTextInput("Pain moved")
        compose.onNodeWithText("Add to episode").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(5, current.severity)
            assertEquals(8, current.updates.single().severity)
            assertEquals(listOf("right_temple"), current.updates.single().locations)
            assertEquals("Pain moved", current.updates.single().notes)
        }
        compose.onNodeWithText("Edit update 1").performScrollTo().assertExists()
    }

    @Test
    fun timelineAllowsEditingAndRemovingAnUpdate() {
        val original = EpisodeUpdate(start + 60_000, 8, listOf("right_temple"))
        var current by mutableStateOf(episode.copy(updates = listOf(original)))
        compose.setContent {
            AppTheme {
                var editing by remember { mutableStateOf<EpisodeUpdate?>(null) }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    EpisodeProgression(
                        current, onAdd = {}, onEdit = { editing = it },
                        onDelete = { current = current.copy(updates = current.updates - it) },
                    )
                }
                editing?.let { update ->
                    UpdateDialog(
                        update, current, update.time, onDismiss = { editing = null },
                        onConfirm = { current = current.copy(updates = listOf(it)); editing = null },
                    )
                }
            }
        }
        compose.onNodeWithText("Edit update 1").performScrollTo().performClick()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        compose.onNodeWithText("Apply update").performClick()
        compose.runOnIdle { assertEquals(3, current.updates.single().severity) }
        compose.onNodeWithText("Remove update 1").performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(current.updates.isEmpty())
            assertEquals(5, current.severity)
        }
    }

    @Test
    fun cannotAddAnUpdateOutsideTheEpisode() {
        compose.setContent {
            AppTheme {
                UpdateDialog(
                    EpisodeUpdate(start + 120_000, 5),
                    episode.copy(endTime = start + 60_000), null,
                    onDismiss = {}, onConfirm = { fail("Must not confirm invalid time") },
                )
            }
        }
        compose.onNodeWithText("Add to episode").assertIsNotEnabled()
        compose.onNodeWithText("An update is after the end time. Adjust the update or the episode's end time.").assertExists()
    }

    @Test
    fun editorSavesUpdatesAndLoadsThemOnReopen() {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        try {
            val repo = EpisodeRepository(db.episodeDao())
            val id = runBlocking { repo.save(episode) }
            var vm by mutableStateOf(EditorViewModel(SavedStateHandle(mapOf("id" to id)), repo))
            var saved = false
            compose.setContent { AppTheme { EpisodeEditorScreen(onDone = { saved = true }, vm = vm) } }
            compose.waitUntil(5_000) { shadowOf(Looper.getMainLooper()).idle(); vm.state != null }
            compose.onNodeWithText("Add update").performScrollTo().performClick()
            compose.onNodeWithText("Update notes").performScrollTo().performTextInput("Persisted progression")
            compose.onNodeWithText("Add to episode").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Discard unsaved changes?").assertExists()
            compose.onNodeWithText("Keep editing").performClick()
            compose.onNodeWithText("Save episode").performScrollTo().performClick()
            compose.waitUntil(5_000) { shadowOf(Looper.getMainLooper()).idle(); saved }
            val stored = runBlocking { repo.get(id)!! }
            assertEquals(1, runBlocking { repo.getAll().size })
            assertEquals(episode.startTime, stored.startTime)
            assertEquals(episode.locations, stored.locations)
            assertEquals("Persisted progression", stored.updates.single().notes)
            compose.runOnIdle { vm = EditorViewModel(SavedStateHandle(mapOf("id" to id)), repo) }
            compose.waitUntil(5_000) { shadowOf(Looper.getMainLooper()).idle(); vm.state != null }
            compose.onNodeWithText("Persisted progression").performScrollTo().assertExists()
        } finally {
            db.close()
        }
    }
}

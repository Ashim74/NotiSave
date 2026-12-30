package com.droidnova.notificationhistory.presentation.screens

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.data.db.NotificationEntity
import com.droidnova.notificationhistory.presentation.screens.app_history.AppHistoryScreen
import com.droidnova.notificationhistory.presentation.screens.deleted.DeletedMessagesScreen
import com.droidnova.notificationhistory.presentation.screens.history.HistoryScreen
import com.droidnova.notificationhistory.presentation.ui.theme.AppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Long-press selection on each list, and that deleting on one leaves the other. Wipes the app's database. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SeparateDeleteTest {

    @get:Rule
    val compose = createComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao = AppDatabase.getInstance(app).notificationDao()

    private fun insert(pkg: String, title: String, at: Long, deleted: Boolean = false) = runBlocking {
        dao.insertApp(
            NotificationEntity(
                packageName = pkg, title = title, message = "m", receivedAt = at,
                deletedAt = if (deleted) at + 1 else null
            )
        )
    }

    private fun longPress(text: String) {
        compose.waitUntilAtLeastOneExists(hasText(text), 10_000)
        // Last: Deleted messages also shows each sender as a filter chip above the list.
        compose.onAllNodesWithText(text).onLast().performTouchInput { longClick() }
        compose.waitUntilAtLeastOneExists(hasContentDescription(app.getString(R.string.content_description_cancel_selection)), 5_000)
    }

    /** The bin in the selection bar, then the dialog's confirm button. */
    private fun deleteSelected(binLabel: Int, confirmLabel: Int) {
        compose.onNodeWithContentDescription(app.getString(binLabel)).performClick()
        compose.waitUntilAtLeastOneExists(hasText(app.getString(R.string.delete_confirmation_title)), 5_000)
        compose.onAllNodesWithText(app.getString(confirmLabel)).onLast().performClick()
    }

    private fun historyTitles() = runBlocking {
        dao.observeAll().first().map { it.title }.toSet()
    }

    private fun deletedTitles() = runBlocking { dao.observeDeleted().first().map { it.title }.toSet() }

    @Test
    fun eachScreenDeletesOnlyItsOwnList() {
        Thread.sleep(1_500) // The debug build seeds sample rows on its first start.
        runBlocking { dao.deleteAllNotifications() }
        val now = System.currentTimeMillis()
        insert(SETTINGS, "Ali", now - 5_000, deleted = true)
        insert(SETTINGS, "Bob", now - 4_000, deleted = true)
        insert(SETTINGS, "Cat", now - 3_000)
        insert(SETTINGS, "Dan", now - 2_000)
        insert(CHROME, "News", now - 1_000)

        val viewModel = MainViewModel(app)
        var screen by mutableIntStateOf(0)
        compose.setContent {
            AppTheme(dynamicColor = false) {
                val nav = rememberNavController()
                when (screen) {
                    0 -> DeletedMessagesScreen(nav, viewModel)
                    1 -> AppHistoryScreen(viewModel, SETTINGS, nav)
                    else -> HistoryScreen(viewModel, nav)
                }
            }
        }

        // Deleted messages: Ali leaves that list only.
        longPress("Ali")
        deleteSelected(R.string.delete, R.string.delete)
        compose.waitUntil(5_000) { deletedTitles() == setOf("Bob") }
        assertEquals(setOf("Ali", "Bob", "Cat", "Dan", "News"), historyTitles())

        // One app's list: two rows at once.
        screen = 1
        longPress("Cat")
        compose.onNodeWithText("Dan").performClick()
        deleteSelected(R.string.delete, R.string.move_to_trash)
        compose.waitUntil(5_000) { historyTitles() == setOf("Ali", "Bob", "News") }

        // History's Apps tab: whole apps. Bob stays in Deleted messages.
        screen = 2
        compose.waitUntilAtLeastOneExists(hasText("Apps"), 10_000)
        compose.onAllNodesWithText("Apps").onFirst().performClick()
        longPress("Settings")
        deleteSelected(R.string.move_to_trash, R.string.move_to_trash)
        compose.waitUntil(5_000) { historyTitles() == setOf("News") }
        assertEquals(setOf("Bob"), deletedTitles())
        runBlocking { dao.emptyTrash() }
        assertEquals(setOf("Bob"), deletedTitles())
    }

    private companion object {
        const val SETTINGS = "com.android.settings"
        const val CHROME = "com.android.chrome"
    }
}

package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.data.BackupState
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.User
import io.github.ezio4518.questline.core.words.AccountTexts
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SignOutTest {
    private val answers = mutableListOf<TasksHere>()
    private var state by mutableStateOf(
        AccountState(
            BackupState(User("me", "me@example.com"), problem = SyncProblem.SIGNED_OUT)
        )
    )

    @Test
    fun afterTheEndOfTheLoginTheUserIsAskedTwice() = runComposeUiTest {
        setContent {
            QuestlineTheme { AccountRows(state, AccountActions(onSignOut = answers::add)) }
        }
        onNodeWithText(AccountTexts.SIGN_OUT).performClick()
        onNodeWithText(AccountTexts.REMOVE).performClick()
        assertEquals(listOf(TasksHere.REMOVE), answers)

        state = state.copy(tasksAtRisk = 3)
        waitForIdle()
        onNodeWithText(AccountTexts.tasksAtRisk(3)).assertExists()
        onNodeWithText(AccountTexts.REMOVE_FOR_GOOD).performClick()
        onNodeWithText(AccountTexts.KEEP).performClick()
        assertEquals(TasksHere.entries.toSet(), answers.toSet())
    }
}

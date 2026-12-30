package io.github.ezio4518.questline

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.notices.DeviceClock
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.rules.Refuse
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.rules.readShared
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.core.words.ShareTexts
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.addedTo
import io.github.ezio4518.questline.core.words.refusal
import io.github.ezio4518.questline.core.words.words
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.QuickAddSheet
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** What the user shares or selects in another app becomes a task, above that app. */
class ShareActivity : ComponentActivity() {
    private val quests: Quests by inject()
    private val settingsRepository: SettingsRepository by inject()
    private val appScope: CoroutineScope by inject()
    private val titles: TitleWriter by inject()
    private val deviceClock: DeviceClock by inject()

    /** One tap on Add is one task, also when the finger is faster than the disk. */
    private var isSaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val shared = intent.sharedText
        if (shared == null) {
            say(
                if (intent.hasExtra(
                        Intent.EXTRA_STREAM
                    )
                ) {
                    ShareTexts.NO_FILES
                } else {
                    ShareTexts.NOTHING
                }
            )
            finish()
            return
        }
        deviceClock.check()
        val days = quests.snapshots.map { it.now.day }.distinctUntilChanged()
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(null)
            val today by days.collectAsStateWithLifecycle(null)
            val clock by deviceClock.style.collectAsStateWithLifecycle()
            val chosen = settings
            val day = today
            if (chosen != null && day != null) {
                QuestlineTheme(chosen, clock, titles) {
                    QuickAddSheet(
                        today = day,
                        onAdd = ::add,
                        onDismiss = ::finish,
                        start = QuickAddInput.of(shared, day.date)
                    )
                }
            }
        }
    }

    private fun add(typed: QuickAdd) {
        if (isSaving) return
        isSaving = true
        // The answer may come after this window is gone.
        appScope.launch(Dispatchers.Main) {
            val result = quests.send(Command.Add(typed.toNewTask()), Surface.SHARE)
            val problem = result.problem(settingsRepository.settings.first().wording.words)
            say(problem ?: addedTo(typed.plannedDate, quests.today()))
            isSaving = false
            if (problem == null) finish()
        }
    }

    private fun say(text: String) =
        Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
}

/** Why the task isn't there, or null when it is. */
internal fun CommandResult.problem(words: Words): String? = when (this) {
    is CommandResult.Failed -> words.notSaved
    is CommandResult.Saved ->
        decision.effects.firstNotNullOfOrNull { it as? Refuse }?.let { words.refusal(it.reason) }
}

/** Null when there is no text. The name of a shared file isn't what the user wants to keep. */
private val Intent.sharedText: CopiedMessage?
    get() {
        val text = getCharSequenceExtra(Intent.EXTRA_TEXT)
            ?: getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
        if (text.isNullOrBlank() && hasExtra(Intent.EXTRA_STREAM)) return null
        return readShared(getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString(), text?.toString())
    }

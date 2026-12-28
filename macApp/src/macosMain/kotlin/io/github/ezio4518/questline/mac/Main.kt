package io.github.ezio4518.questline.mac

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.data.openSettingsRepository
import io.github.ezio4518.questline.core.data.openStorage
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.words.words
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.panel.NotchPlace
import io.github.ezio4518.questline.feature.panel.NotchRoute
import io.github.ezio4518.questline.feature.panel.NotchTheme
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationActivationPolicy

/** Lives as long as the program. */
private class QuestlineOnMac {
    private val logger = ConsoleLogger()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = openSettingsRepository(logger)
    private val quests = Quests(openStorage(settings).tasks, settings, background, logger)

    private val today = TodayViewModel(quests, flowOf(CalendarSnapshot.Off), Surface.PANEL)
    private val prompts = PromptsViewModel(quests, SavedStateHandle(), Surface.PANEL)

    private val notch = NotchController(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
        isAsking = { prompts.prompt.value.let { it != null && it !is Prompt.FinalBoss } },
        stopAsking = { prompts.answer(PromptAnswer.Close) }
    ) { notch, place -> Content(notch, place) }
    private val menuBarItem = MenuBarItem(notch::toggle)

    fun start() {
        notch.start()
        registerHotKey(notch::toggle)
        background.launch { quests.keepDayOpen() }
    }

    @Composable
    private fun Content(notch: NotchController, place: NotchPlace) {
        val settings by settings.settings.collectAsStateWithLifecycle(AppSettings())
        QuestlineTheme(words = settings.wording.words) {
            NotchTheme {
                NotchRoute(
                    state = notch.state,
                    place = place,
                    todayViewModel = today,
                    promptsViewModel = prompts,
                    onEarsChange = { notch.hasEars = it },
                    onEventOpen = {}
                )
            }
        }
    }
}

fun main() {
    val app = NSApplication.sharedApplication
    app.setActivationPolicy(NSApplicationActivationPolicy.NSApplicationActivationPolicyAccessory)
    QuestlineOnMac().start()
    app.run()
}

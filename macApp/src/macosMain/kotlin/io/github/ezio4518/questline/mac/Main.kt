package io.github.ezio4518.questline.mac

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Surface as Sender
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.words.words
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.isDark
import io.github.ezio4518.questline.feature.onboarding.openIntroForNewUser
import io.github.ezio4518.questline.feature.panel.NotchPlace
import io.github.ezio4518.questline.feature.panel.NotchRoute
import io.github.ezio4518.questline.feature.panel.NotchTheme
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.rituals.MissedDays
import io.github.ezio4518.questline.feature.shell.QuestlineShell
import io.github.ezio4518.questline.feature.shell.ShellState
import io.github.ezio4518.questline.feature.shell.Tab
import io.github.ezio4518.questline.feature.today.TodayViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.core.context.startKoin
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationActivationPolicy

/** Lives as long as the program. */
private class QuestlineOnMac(koin: Koin) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val background: CoroutineScope = koin.get()
    private val repository: SettingsRepository = koin.get()
    private val quests: Quests = koin.get()
    private val missed: MissedDays = koin.get()
    private val look = SystemLook()
    private val sync: SyncOnMac = koin.get()

    private val notchDay =
        TodayViewModel(quests, koin.get<CalendarFeed>().snapshots, Sender.PANEL)
    private val notchPrompts = PromptsViewModel(quests, SavedStateHandle(), Sender.PANEL)
    private val prompts = PromptsViewModel(quests, SavedStateHandle(), Sender.APP)
    private val shell = ShellState()

    private val notch = NotchController(
        scope = scope,
        isAsking = { notchPrompts.prompt.value.let { it != null && it !is Prompt.FinalBoss } },
        stopAsking = { notchPrompts.answer(PromptAnswer.Close) },
        onLook = sync::refresh
    ) { notch, place -> InNotch(notch, place) }
    private val laterWindow = lazy { AppWindow(onLook = sync::refresh) { InWindow() } }
    private val window by laterWindow
    private val google = GoogleOnMac(koin.get(), koin.get()) { window.window }
    private val updates = UpdatesOnMac(scope, koin.get()) {
        notch.state.openness > 0f || laterWindow.isInitialized() && window.isOpen
    }
    private val export = ExportOnMac(koin.get(), quests, koin.get(), scope)
    private val menuBarItem = MenuBarItem(notch::toggle, window::show, ::openSettings)
    private val mainMenu = MainMenu(notch::add, ::openSettings)

    fun start(byUser: Boolean) {
        NSApplication.sharedApplication.mainMenu = mainMenu.menu
        notch.start()
        registerHotKey(notch::toggle)
        missed.startIn(background)
        sync.start()
        updates.start()
        scope.launch {
            repository.openIntroForNewUser(quests)
            if (byUser) open()
        }
        scope.launch {
            repository.settings.collect { notch.opensInFullScreen = it.notch.opensInFullScreen }
        }
    }

    fun open(task: TaskId? = null) {
        notch.close()
        task?.let { prompts.act(TaskAction.Open(it)) }
        window.show()
    }

    private fun openSettings() {
        prompts.closeTask()
        shell.tab = Tab.SETTINGS
        open()
    }

    @Composable
    private fun InNotch(notch: NotchController, place: NotchPlace) {
        val settings by repository.settings.collectAsStateWithLifecycle(AppSettings())
        QuestlineTheme(words = settings.wording.words) {
            NotchTheme {
                NotchRoute(
                    state = notch.state,
                    place = place,
                    todayViewModel = notchDay,
                    promptsViewModel = notchPrompts,
                    showsDay = settings.notch.showsDay,
                    onAppOpen = ::open,
                    onEarsChange = { notch.hasEars = it },
                    onEventOpen = NoCalendar::open
                )
            }
        }
    }

    @Composable
    private fun InWindow() {
        val stored by repository.settings.collectAsStateWithLifecycle(null)
        val settings = stored ?: return
        val isDark = settings.isDark(look.isDark)
        QuestlineTheme(dark = isDark, words = settings.wording.words) {
            val background = MaterialTheme.colorScheme.background
            LaunchedEffect(background) { window.paint(background, isDark) }
            Surface(Modifier.fillMaxSize(), color = background) {
                QuestlineShell(
                    calendar = NoCalendar,
                    google = google,
                    onExport = { export.export(it, window.window) },
                    showsIntro = settings.intro == Intro.OPEN,
                    hasKeyboard = true,
                    state = shell,
                    prompts = prompts
                )
            }
        }
    }
}

/** AppKit keeps its delegate only weakly. */
private lateinit var delegate: AppDelegate

fun main() {
    val app = NSApplication.sharedApplication
    app.setActivationPolicy(NSApplicationActivationPolicy.NSApplicationActivationPolicyAccessory)
    val questline = QuestlineOnMac(startKoin { modules(macModule) }.koin)
    delegate = AppDelegate(onStart = questline::start, onOpen = { questline.open() })
    app.delegate = delegate
    app.run()
}

package io.github.ezio4518.questline.mac

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ezio4518.questline.core.analytics.AnalyticsTracker
import io.github.ezio4518.questline.core.analytics.Permission
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.analytics.offerAnswered
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.LoginItem
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Surface as Sender
import io.github.ezio4518.questline.core.data.closeBanner
import io.github.ezio4518.questline.core.data.problems
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.DeviceClock
import io.github.ezio4518.questline.core.notices.NoticeAction
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.words.words
import io.github.ezio4518.questline.feature.components.LocalCopied
import io.github.ezio4518.questline.feature.components.LocalTitleWriter
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.message
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.isDark
import io.github.ezio4518.questline.feature.onboarding.openIntroOnNewDevice
import io.github.ezio4518.questline.feature.panel.NotchPlace
import io.github.ezio4518.questline.feature.panel.NotchRoute
import io.github.ezio4518.questline.feature.panel.NotchTheme
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.rituals.MissedDays
import io.github.ezio4518.questline.feature.rituals.OpenRitual
import io.github.ezio4518.questline.feature.shell.Offer
import io.github.ezio4518.questline.feature.shell.QuestlineShell
import io.github.ezio4518.questline.feature.shell.ShellState
import io.github.ezio4518.questline.feature.shell.Tab
import io.github.ezio4518.questline.feature.today.TodayViewModel
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.core.context.startKoin
import platform.AppKit.NSApplication
import platform.AppKit.NSApplicationActivationPolicy
import platform.AppKit.NSEvent
import platform.AppKit.NSEventMaskKeyDown
import platform.AppKit.NSEventMaskLeftMouseDown
import platform.AppKit.NSEventMaskRightMouseDown

private val STOPS_EVERY = 1.hours

/** Lives as long as the program. */
private class QuestlineOnMac(private val koin: Koin) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val background: CoroutineScope = koin.get()
    private val repository: SettingsRepository = koin.get()
    private val quests: Quests = koin.get()
    private val missed: MissedDays = koin.get()
    private val look = SystemLook()
    private val sync: SyncOnMac = koin.get()
    private val day: DayOnMac = koin.get()
    private val stops: RemoteStops = koin.get()
    private val calendar: CalendarAccessOnMac = koin.get()
    private val notices: NoticesOnMac = koin.get()
    private val noticeCare: NoticeCare = koin.get()
    private val loginItem: LoginItem = koin.get()
    private val answers: PermissionAnswers = koin.get()
    private val analytics: AnalyticsTracker = koin.get()
    private val inFront: WindowInFront = koin.get()
    private val titles: TitleWriter = koin.get()
    private val deviceClock: DeviceClock = koin.get()
    private val noticeProblem = noticeCare.problems(quests, repository)

    private val displays: Displays = koin.get()
    private val notchDay =
        TodayViewModel(quests, koin.get<CalendarFeed>().snapshots, Sender.PANEL)
    private val notchPrompts = PromptsViewModel(quests, SavedStateHandle(), Sender.PANEL)
    private val prompts = PromptsViewModel(quests, SavedStateHandle(), Sender.APP)
    private val rituals = OpenRitual(SavedStateHandle(), quests)
    private val shell = ShellState()

    private val notch = NotchController(
        scope = scope,
        displays = displays,
        isAsked = { notchPrompts.prompt.value != null },
        isAsking = { notchPrompts.prompt.value.let { it != null && it !is Prompt.FinalBoss } },
        stopAsking = { notchPrompts.answer(PromptAnswer.Close) },
        onLook = ::lookAtList
    ) { notch, place -> WithCopied(titles) { InNotch(notch, place) } }
    private val laterWindow = lazy {
        val onLeave = {
            inFront.left()
            answers.appLeft()
        }
        AppWindow(::look, onLeave) { WithCopied(titles) { InWindow() } }
    }
    private val window by laterWindow
    private val google = GoogleOnMac(koin.get(), koin.get()) { window.window }
    private val updates = UpdatesOnMac(
        scope = scope,
        logger = koin.get(),
        isBusy = { notch.state.openness > 0f || notch.state.draft != null },
        isSeen = { laterWindow.isInitialized() && window.isOpen }
    )
    private val export = ExportOnMac(koin.get(), quests, koin.get(), scope)
    private val menuBarItem = MenuBarItem(notch::show, ::addCopied, { open() }, ::openSettings)
    private val mainMenu = MainMenu(notch::add, ::openSettings)

    fun start(byUser: Boolean) {
        NSApplication.sharedApplication.mainMenu = mainMenu.menu
        notch.start()
        registerHotKeys(koin.get()) {
            when (it) {
                HotKey.OPEN -> notch.toggle()
                HotKey.ADD_COPIED -> addCopied()
            }
        }
        // Before the first command, because nobody repeats what came out of it.
        analytics.startIn(background)
        analytics.watch(koin.get<CalendarFeed>().state, background)
        missed.startIn(background)
        notices.start(::follow)
        noticeCare.check()
        sync.start()
        // A window that stays in front over night never comes to the front in the morning.
        watchPresses { background.launch { day.look() } }
        updates.start()
        scope.launch {
            repository.openIntroOnNewDevice()
            if (byUser) open()
        }
        scope.launch {
            while (true) {
                stops.refresh()
                delay(STOPS_EVERY)
            }
        }
        scope.launch {
            repository.settings.collect { notch.opensInFullScreen = it.notch.opensInFullScreen }
        }
        scope.launch { displays.hasNotch.collect(menuBarItem::follow) }
    }

    /** The user is back, maybe from the System Settings. */
    private fun look() {
        inFront.came()
        notch.close()
        lookAtList()
        noticeCare.check()
        calendar.check()
        loginItem.check()
    }

    private fun lookAtList() {
        deviceClock.check()
        background.launch { day.look() }
        sync.refresh()
    }

    private fun follow(answer: NoticeAnswer) {
        answer.event?.let { return calendar.open(it) }
        prompts.closeTask()
        answer.task?.let { id ->
            val pushes = answer.action == NoticeAction.PUSH_IN_APP
            prompts.act(if (pushes) TaskAction.Push(id) else TaskAction.Open(id))
        }
        when (answer.kind) {
            NoticeKind.LOCK_IN -> rituals.show(Ritual.LOCK_IN)
            NoticeKind.WRAP_UP -> rituals.show(Ritual.WRAP_UP)
            NoticeKind.CALENDAR_BROKEN -> calendar.fix(CalendarProblem.NOT_ALLOWED)
            else -> Unit
        }
        open()
    }

    private fun answer(offer: Offer, isWanted: Boolean) {
        background.launch { analytics.offerAnswered(Permission.CALENDAR, isWanted) }
        if (offer == Offer.CALENDAR && isWanted) return calendar.connect()
        scope.launch {
            repository.update { it.copy(calendar = it.calendar.answered(isOn = false)) }
        }
    }

    private fun addCopied() {
        // Before the panel opens, while the other app is surely in front.
        val message = CopiedOnMac.message()
        scope.launch { notch.add(QuickAddInput.ofCopied(message, quests.today())) }
    }

    fun open(task: TaskId? = null) {
        notch.close()
        task?.let { prompts.act(TaskAction.Open(it)) }
        window.show()
    }

    /** What lies above the tabs would hide them. */
    private fun openSettings() {
        rituals.close()
        missed.close()
        openAt(Tab.SETTINGS)
    }

    private fun openAt(tab: Tab) {
        prompts.closeTask()
        shell.tab = tab
        open()
    }

    @Composable
    private fun InNotch(notch: NotchController, place: NotchPlace) {
        val settings by repository.settings.collectAsStateWithLifecycle(AppSettings())
        val clock by deviceClock.style.collectAsStateWithLifecycle()
        QuestlineTheme(words = settings.wording.words, clock = clock) {
            NotchTheme {
                NotchRoute(
                    state = notch.state,
                    place = place,
                    todayViewModel = notchDay,
                    promptsViewModel = notchPrompts,
                    showsDay = settings.notch.showsDay,
                    onAppOpen = { if (it == null) openAt(Tab.TODAY) else open(it) },
                    onEarsChange = { notch.hasEars = it },
                    onBusyChange = notch::look,
                    onClose = notch::close,
                    onEventOpen = calendar::open,
                    onLinkOpen = {
                        // The browser would open below the panel.
                        notch.close()
                        openOnMac(it)
                    }
                )
            }
        }
    }

    @Composable
    private fun InWindow() {
        val stored by repository.settings.collectAsStateWithLifecycle(null)
        val settings = stored ?: return
        val problem by noticeProblem.collectAsStateWithLifecycle(null)
        val updateStep by updates.step.collectAsStateWithLifecycle()
        val isDark = settings.isDark(look.isDark)
        val clock by deviceClock.style.collectAsStateWithLifecycle()
        QuestlineTheme(dark = isDark, words = settings.wording.words, clock = clock) {
            val background = MaterialTheme.colorScheme.background
            LaunchedEffect(background) { window.paint(background, isDark) }
            Surface(Modifier.fillMaxSize(), color = background) {
                QuestlineShell(
                    calendar = calendar,
                    google = google,
                    onExport = { export.export(it, window.window) },
                    onLinkOpen = ::openOnMac,
                    showsIntro = settings.intro.isOpen,
                    offer = Offer.CALENDAR.takeIf { settings.calendar.run { isOffered && !isOn } },
                    onOfferAnswer = ::answer,
                    noticeProblem = problem,
                    onNoticeFix = { noticeCare.openNotificationSettings() },
                    onNoticeClose = { scope.launch { repository.closeBanner(it) } },
                    updateStep = updateStep,
                    onUpdate = updates::goOn,
                    hasKeyboard = true,
                    state = shell,
                    prompts = prompts,
                    rituals = rituals
                )
            }
        }
    }
}

@Composable
private fun WithCopied(titles: TitleWriter, content: @Composable () -> Unit) =
    CompositionLocalProvider(
        LocalCopied provides CopiedOnMac,
        LocalTitleWriter provides titles,
        content = content
    )

/** Hears of every key and click in the windows of this app. */
private fun watchPresses(onPress: () -> Unit) {
    val presses = NSEventMaskKeyDown or NSEventMaskLeftMouseDown or NSEventMaskRightMouseDown
    NSEvent.addLocalMonitorForEventsMatchingMask(presses) { event ->
        onPress()
        event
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

package io.github.ezio4518.questline

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.Intent.CATEGORY_LAUNCHER
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.ReportDrawn
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.ezio4518.questline.core.analytics.AnalyticsTracker
import io.github.ezio4518.questline.core.analytics.Permission
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.analytics.offerAnswered
import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.WHILE_LOOKING
import io.github.ezio4518.questline.core.data.closeBanner
import io.github.ezio4518.questline.core.data.problems
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.debug
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.notices.DeviceClock
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.isDark
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.rituals.OpenRitual
import io.github.ezio4518.questline.feature.shell.Offer
import io.github.ezio4518.questline.feature.shell.QuestlineShell
import io.github.ezio4518.questline.feature.shell.ShellState
import io.github.ezio4518.questline.feature.shell.Tab
import io.github.ezio4518.questline.feature.shell.offer
import io.github.ezio4518.questline.logging.ScreenRecording
import io.github.ezio4518.questline.panel.PanelService
import io.github.ezio4518.questline.panel.canShowPanel
import io.github.ezio4518.questline.update.UpdateCheck
import io.github.ezio4518.questline.update.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

private enum class Event { ACTIVITY_CREATED }

private enum class Field { RESTORED }

class MainActivity : ComponentActivity() {
    private val logger: Logger by inject()
    private val quests: Quests by inject()
    private val backup: Backup by inject()
    private val connections: Connections by inject()
    private val settingsRepository: SettingsRepository by inject()
    private val panelCare: PanelCare by inject()
    private val noticeCare: NoticeCare by inject()
    private val analytics: AnalyticsTracker by inject()
    private val answers: PermissionAnswers by inject()
    private val recording: ScreenRecording by inject()
    private val stops: RemoteStops by inject()
    private val updates: Updates by inject()
    private val firstLook: FirstLook by inject()
    private val appScope: CoroutineScope by inject()
    private val titles: TitleWriter by inject()
    private val deviceClock: DeviceClock by inject()
    private val prompts: PromptsViewModel by viewModel()
    private val rituals: OpenRitual by viewModel()

    private lateinit var calendar: CalendarAccess
    private lateinit var export: ExportAccess
    private lateinit var noticeQuestion: PermissionQuestion
    private var hasContent = false
    private var asksForToday by mutableStateOf(false)
    private val noticeProblem by lazy { noticeCare.problems(quests, settingsRepository) }
    private val google by lazy { GoogleAccess(this, logger) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isLauncherAboveOurTask()) return finish()
        enableEdgeToEdge()
        calendar = CalendarAccess(this, get(), settingsRepository, answers)
        export = ExportAccess(this, get(), quests, get(), logger)
        noticeQuestion =
            PermissionQuestion(this, Manifest.permission.POST_NOTIFICATIONS, ::noticesAnswered)
        logger.debug(Event.ACTIVITY_CREATED) {
            put(Field.RESTORED, savedInstanceState != null)
        }
        keepUpToDate()
        // After a turn of the phone, the intent is still the old one.
        if (savedInstanceState == null && !intent.isFromHistory) follow(intent)
        setContent { Content() }
        keepStartScreenUntil { hasContent }
    }

    private fun keepUpToDate() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                backup.syncBeforeTheDay()
                quests.keepDayOpen()
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { connections.follow() }
                backup.follow(WHILE_LOOKING)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                deviceClock.check()
                noticeCare.check()
                calendar.check()
                // It can wait for a download, and the panel must not.
                launch { updates.look() }
                keepPanelOn()
            }
        }
    }

    @Composable
    private fun Content() {
        val settings by firstLook.settings.collectAsStateWithLifecycle()
        settings?.let {
            SideEffect { hasContent = true }
            SystemBars(it.isDark(isSystemInDarkTheme()))
            val health by panelCare.health.collectAsStateWithLifecycle()
            val updateStep by updates.step.collectAsStateWithLifecycle()
            val canUpdate by updates.isAllowed.collectAsStateWithLifecycle()
            val noticeProblem by noticeProblem.collectAsStateWithLifecycle(null)
            val clock by deviceClock.style.collectAsStateWithLifecycle()
            QuestlineTheme(it, clock, titles) {
                QuestlineShell(
                    calendar = calendar,
                    google = google,
                    onExport = export::export,
                    onLinkOpen = ::openPage,
                    showsIntro = it.intro.isOpen,
                    panelProblem = health.problem(it.panel),
                    offer = offerFor(it),
                    onOfferAnswer = ::answer,
                    noticeProblem = noticeProblem,
                    onNoticeFix = ::fix,
                    onNoticeClose = { problem ->
                        lifecycleScope.launch { settingsRepository.closeBanner(problem) }
                    },
                    updateStep = updateStep,
                    onUpdate = { lifecycleScope.launch { updates.goOn() } },
                    onUpdatesAllow = if (canUpdate || !isPublished) {
                        null
                    } else {
                        { lifecycleScope.launch { updates.askToAllow() } }
                    },
                    atContent = { ReportDrawn() },
                    state = rememberShellState(asksForToday) { asksForToday = false }
                )
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lifecycleScope.launch { recording.follow(this@MainActivity) }
    }

    override fun onStop() {
        answers.appLeft()
        if (!isChangingConfigurations) {
            // The scope of the activity can end before the disk answers.
            appScope.launch(Dispatchers.IO) {
                if (applicationContext.isPublished) UpdateCheck.soon(applicationContext)
            }
        }
        super.onStop()
    }

    private fun answer(offer: Offer, isWanted: Boolean) {
        val needed = when (offer) {
            Offer.PANEL -> Permission.OVERLAY
            Offer.CALENDAR -> Permission.CALENDAR
        }
        appScope.launch { analytics.offerAnswered(needed, isWanted) }
        if (offer == Offer.CALENDAR && isWanted) return calendar.connect()
        lifecycleScope.launch {
            settingsRepository.update {
                when (offer) {
                    Offer.PANEL -> it.copy(panel = it.panel.answered(isOn = isWanted))
                    Offer.CALENDAR -> it.copy(calendar = it.calendar.answered(isOn = false))
                }
            }
            if (isWanted && !canShowPanel()) panelCare.askToShow()
        }
    }

    /** Also after the user came back from the screen with the permission. */
    private suspend fun keepPanelOn() {
        panelCare.check()
        panelSwitch(settingsRepository, stops).collect { isWanted ->
            if (isWanted && canShowPanel()) PanelService.start(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        intent.notice?.let { kind ->
            lifecycleScope.launch { analytics.noticeOpened(kind) }
            if (kind == NoticeKind.CALENDAR_BROKEN) calendar.fix(CalendarProblem.NOT_ALLOWED)
        }
        if (intent.asksForToday) {
            prompts.closeTask()
            asksForToday = true
        }
        intent.task?.let { id ->
            prompts.act(if (intent.asksForPush) TaskAction.Push(id) else TaskAction.Open(id))
        }
        intent.ritual?.let { ritual ->
            // The details would lie on top of it.
            prompts.closeTask()
            rituals.show(ritual)
        }
    }

    private fun fix(problem: NoticeProblem) = when (problem) {
        NoticeProblem.BLOCKED ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                noticeQuestion.ask()
            } else {
                noticeCare.openNotificationSettings()
            }

        NoticeProblem.LATE -> noticeCare.openAlarmSettings()
    }

    private fun noticesAnswered(answer: PermissionAnswer) {
        noticeCare.check()
        when (answer) {
            PermissionAnswer.GIVEN -> answers.decided(Permission.NOTIFICATIONS, isGranted = true)
            PermissionAnswer.REFUSED -> answers.decided(Permission.NOTIFICATIONS, isGranted = false)
            PermissionAnswer.CLOSED -> answers.closed(Permission.NOTIFICATIONS)
            PermissionAnswer.NOT_SHOWN -> noticeCare.openNotificationSettings()
        }
    }
}

/** The system's icons follow the app's theme, which can differ from the phone's. */
@Composable
private fun ComponentActivity.SystemBars(dark: Boolean) = LaunchedEffect(dark) {
    // Not `auto`, which lets Android lay a strip of its own behind the three buttons.
    val bars = if (dark) {
        SystemBarStyle.dark(Color.TRANSPARENT)
    } else {
        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    }
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
}

/** Android takes its start screen away with the first frame, and an empty one would flash. */
private fun Activity.keepStartScreenUntil(hasContent: () -> Boolean) {
    val content = findViewById<View>(android.R.id.content)
    content.viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (hasContent()) content.viewTreeObserver.removeOnPreDrawListener(this)
                return hasContent()
            }
        }
    )
}

/**
 * Android puts a second window above another app's screen in our task, such as the one that asks for
 * a file, when the first start didn't come from the launcher.
 */
private fun Activity.isLauncherAboveOurTask() =
    !isTaskRoot && intent.action == Intent.ACTION_MAIN && intent.hasCategory(CATEGORY_LAUNCHER)

/** Without the panel on a phone where nobody can allow it. */
private fun Context.offerFor(settings: AppSettings): Offer? = if (canGetPanel()) {
    settings.offer
} else {
    settings.copy(panel = settings.panel.copy(isOffered = false)).offer
}

/** @param onToday the tab is open, so the wish is used up. */
@Composable
private fun rememberShellState(asksForToday: Boolean, onToday: () -> Unit): ShellState {
    val shell = rememberSaveable(saver = ShellState.Saver) { ShellState() }
    val latestOnToday by rememberUpdatedState(onToday)
    LaunchedEffect(asksForToday) {
        if (asksForToday) {
            shell.tab = Tab.TODAY
            latestOnToday()
        }
    }
    return shell
}

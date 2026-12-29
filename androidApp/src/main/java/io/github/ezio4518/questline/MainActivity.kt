package io.github.ezio4518.questline

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.data.WHILE_LOOKING
import io.github.ezio4518.questline.core.data.problems
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.debug
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.isDark
import io.github.ezio4518.questline.feature.onboarding.openIntroForNewUser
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
    private val titles: TitleWriter by inject()
    private val prompts: PromptsViewModel by viewModel()
    private val rituals: OpenRitual by viewModel()

    private lateinit var calendar: CalendarAccess
    private lateinit var export: ExportAccess
    private var knowsUser by mutableStateOf(false)
    private var asksForToday by mutableStateOf(false)
    private val noticeProblem by lazy { noticeCare.problems(quests, settingsRepository) }
    private val google by lazy { GoogleAccess(this, logger) }

    private val permission = registerForActivityResult(RequestPermission()) { isGiven ->
        noticeCare.check()
        // Android shows its question only twice. After that, only its settings are left.
        if (isGiven || mayAskAgain()) {
            answers.decided(Permission.NOTIFICATIONS, isGiven)
        } else {
            noticeCare.openNotificationSettings()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        calendar = CalendarAccess(this, get(), settingsRepository, answers)
        export = ExportAccess(this, get(), quests, get(), logger)
        logger.debug(Event.ACTIVITY_CREATED) {
            put(Field.RESTORED, savedInstanceState != null)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                backup.syncBeforeTheDay()
                quests.keepDayOpen()
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { stops.refresh() }
                launch { connections.follow() }
                backup.follow(WHILE_LOOKING)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                noticeCare.check()
                calendar.check()
                updates.look()
                keepPanelOn()
            }
        }
        lifecycleScope.launch {
            settingsRepository.openIntroForNewUser(quests)
            knowsUser = true
        }
        // After a turn of the phone, the intent is still the old one.
        if (savedInstanceState == null) follow(intent)
        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(null)
            // The window behind stays empty for the moment of the first read. The default theme
            // would flash for a user who chose another one, and Today for a new one.
            settings?.takeIf { knowsUser }?.let {
                SystemBars(it.isDark(isSystemInDarkTheme()))
                val health by panelCare.health.collectAsStateWithLifecycle()
                val updateStep by updates.step.collectAsStateWithLifecycle()
                val noticeProblem by noticeProblem.collectAsStateWithLifecycle(null)
                QuestlineTheme(it, titles) {
                    QuestlineShell(
                        calendar = calendar,
                        google = google,
                        onExport = export::export,
                        onLinkOpen = ::openPage,
                        showsIntro = it.intro == Intro.OPEN,
                        panelProblem = health.problem(it.panel),
                        offer = it.offer,
                        onOfferAnswer = ::answer,
                        noticeProblem = noticeProblem,
                        onNoticeFix = ::fix,
                        updateStep = updateStep,
                        onUpdate = { lifecycleScope.launch { updates.goOn() } },
                        state = rememberShellState(asksForToday) { asksForToday = false }
                    )
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lifecycleScope.launch { recording.follow(this@MainActivity) }
    }

    override fun onStop() {
        answers.appLeft()
        if (!isDebuggable && !isChangingConfigurations) {
            // The scope of the activity can end before the disk answers.
            get<CoroutineScope>().launch(Dispatchers.IO) {
                UpdateCheck.soon(applicationContext)
            }
        }
        super.onStop()
    }

    private fun answer(offer: Offer, isWanted: Boolean) {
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
        combine(settingsRepository.settings, stops.stopped) { settings, stopped ->
            settings.panel.isOn && Stoppable.PANEL !in stopped
        }.distinctUntilChanged().collect { isWanted ->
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
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                noticeCare.openNotificationSettings()
            }

        NoticeProblem.LATE -> noticeCare.openAlarmSettings()
    }

    private fun mayAskAgain() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)

    /** The system's icons follow the app's theme, which can differ from the phone's. */
    @Composable
    private fun SystemBars(dark: Boolean) = LaunchedEffect(dark) {
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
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

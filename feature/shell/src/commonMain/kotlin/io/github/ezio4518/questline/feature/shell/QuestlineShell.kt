package io.github.ezio4518.questline.feature.shell

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.PanelProblem
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.UpdateStep
import io.github.ezio4518.questline.core.model.day
import io.github.ezio4518.questline.core.words.NoticeTexts
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.core.words.UpdateTexts
import io.github.ezio4518.questline.feature.components.CheerHost
import io.github.ezio4518.questline.feature.components.LinkOpener
import io.github.ezio4518.questline.feature.components.MeetingActions
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.RowCursorHost
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.details.DetailsRoute
import io.github.ezio4518.questline.feature.inbox.InboxRoute
import io.github.ezio4518.questline.feature.prompts.Message
import io.github.ezio4518.questline.feature.prompts.MessageBar
import io.github.ezio4518.questline.feature.prompts.Prompts
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.rituals.CatchUpRoute
import io.github.ezio4518.questline.feature.rituals.LockInRoute
import io.github.ezio4518.questline.feature.rituals.MissedDays
import io.github.ezio4518.questline.feature.rituals.OpenRitual
import io.github.ezio4518.questline.feature.rituals.WrapUpRoute
import io.github.ezio4518.questline.feature.settings.ExportFormat
import io.github.ezio4518.questline.feature.settings.GoogleLogin
import io.github.ezio4518.questline.feature.settings.SettingsRoute
import io.github.ezio4518.questline.feature.today.TodayRoute
import io.github.ezio4518.questline.feature.upcoming.UpcomingRoute
import io.github.ezio4518.questline.feature.vault.VaultRoute
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What can be on the screen. */
private sealed interface Screen {
    data object Intro : Screen

    data class OfTab(val tab: Tab) : Screen

    data class OfRitual(val ritual: Ritual) : Screen

    data object CatchUp : Screen

    data class Details(val id: String) : Screen
}

/** Where the user is, for what is outside of the shell. */
@Stable
class ShellState(tab: Tab = Tab.TODAY) {
    var tab by mutableStateOf(tab)

    /** Settings has yet to scroll to the panel. */
    internal var asksForPanel by mutableStateOf(false)
        private set

    internal fun openPanelSettings() {
        asksForPanel = true
        tab = Tab.SETTINGS
    }

    internal fun panelIsShown() {
        asksForPanel = false
    }

    companion object {
        val Saver: Saver<ShellState, Tab> = Saver({ it.tab }, ::ShellState)
    }
}

/**
 * The whole app below the theme: the screens, the questions above them and the message bar.
 *
 * @param onLinkOpen shows a page in the browser. Links in the texts of the user go there too.
 * @param showsIntro the pages for a new user stand in place of everything else.
 * @param panelProblem is shown on Today and leads to Settings.
 * @param offer stands on Today until [onOfferAnswer] gets the answer.
 * @param noticeProblem is shown on Today, and a tap on it calls [onNoticeFix]. [onNoticeClose] is
 * for its button to close it.
 * @param updateStep is shown on Today, and a tap on it calls [onUpdate].
 * @param onUpdatesAllow leads to the permission for updates. Null hides its row in the settings.
 * @param atContent comes on the screen together with the tasks of Today, which ends a start.
 * @param hasKeyboard the device is used with a keyboard and a pointer, and not with fingers.
 */
@Composable
fun QuestlineShell(
    calendar: CalendarActions,
    google: GoogleLogin,
    onExport: (ExportFormat) -> Unit,
    onLinkOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    showsIntro: Boolean = false,
    panelProblem: PanelProblem? = null,
    offer: Offer? = null,
    onOfferAnswer: (Offer, Boolean) -> Unit = { _, _ -> },
    noticeProblem: NoticeProblem? = null,
    onNoticeFix: (NoticeProblem) -> Unit = {},
    onNoticeClose: (NoticeProblem) -> Unit = {},
    updateStep: UpdateStep? = null,
    onUpdate: () -> Unit = {},
    onUpdatesAllow: (() -> Unit)? = null,
    atContent: @Composable () -> Unit = {},
    hasKeyboard: Boolean = false,
    state: ShellState = rememberSaveable(saver = ShellState.Saver) { ShellState() },
    prompts: PromptsViewModel = koinViewModel(),
    rituals: OpenRitual = koinViewModel(),
    missed: MissedDays = koinInject()
) {
    val openTask by prompts.openTask.collectAsStateWithLifecycle()
    val openRitual by rituals.ritual.collectAsStateWithLifecycle()
    val missedTasks by missed.tasksByDay.collectAsStateWithLifecycle()
    val prompt by prompts.prompt.collectAsStateWithLifecycle()
    val message by prompts.message.collectAsStateWithLifecycle()
    val banners = listOfNotNull(
        noticeProblem?.let { noticeBanner(it, onNoticeFix, onNoticeClose) },
        panelProblem?.let(PanelTexts::problem)?.let { Banner(it, state::openPanelSettings) },
        updateStep?.let { Banner(UpdateTexts.step(it), onUpdate) }
    )
    val meetings = remember(calendar, prompts) { meetingActions(calendar, prompts) }
    val undo: (Message) -> Unit = { prompts.undo(it, calendar::askAgain) }
    val screen = @Composable { screen: Screen ->
        RowCursorHost(hasKeyboard, isAsked = prompt != null) {
            ScreenContent(
                screen = screen,
                banner = bannersAbove(banners, offer, onOfferAnswer),
                calendar = calendar,
                google = google,
                meetings = meetings,
                onAction = prompts::act,
                onNoticeFix = onNoticeFix,
                onExport = onExport,
                onLinkOpen = onLinkOpen,
                state = state,
                onUpdatesAllow = onUpdatesAllow,
                onTaskClose = prompts::closeTask,
                onRitualOpen = rituals::show,
                onRitualClose = rituals::close,
                onCatchUpClose = missed::close,
                onSay = prompts::say,
                atContent = atContent
            ) {
                MessageBar(message, undo, prompts::forget, isCovered = prompt != null)
            }
        }
    }

    // Every tab has its own entry all the time, so it is as the user left it after a visit to
    // another one.
    val intro = entriesOf(if (showsIntro) Screen.Intro else null, screen)
    val tabs = Tab.entries.associateWith { entriesOf(Screen.OfTab(it), screen) }
    val ritual = entriesOf(openRitual?.let(Screen::OfRitual), screen)
    val catchUp = entriesOf(missedTasks?.let { Screen.CatchUp }, screen)
    val above = ritual + catchUp + entriesOf(openTask?.let(Screen::Details), screen)
    LinkOpener(onLinkOpen) {
        CheerHost(prompts.cheers, modifier) {
            TabFrame(state.tab, { state.tab = it }, showsTabs = !showsIntro && above.isEmpty()) {
                NavDisplay(
                    // Today is below every other tab, so that Back leads there first and then out.
                    entries = intro.ifEmpty {
                        setOf(Tab.TODAY, state.tab).flatMap(tabs::getValue) + above
                    },
                    transitionSpec = { fade() },
                    popTransitionSpec = { fade() },
                    predictivePopTransitionSpec = { fade() },
                    onBack = { goBack(prompts, missed, rituals, state) }
                )
            }
        }
    }
    if (!showsIntro) Prompts(prompt, prompts::answer)
}

/** Closes what is on top. */
private fun goBack(
    prompts: PromptsViewModel,
    missed: MissedDays,
    rituals: OpenRitual,
    state: ShellState
) = when {
    prompts.openTask.value != null -> prompts.closeTask()
    missed.tasksByDay.value != null -> missed.close()
    rituals.ritual.value != null -> rituals.close()
    else -> state.tab = Tab.TODAY
}

@Composable
private fun ScreenContent(
    screen: Screen,
    banner: (@Composable () -> Unit)?,
    calendar: CalendarActions,
    google: GoogleLogin,
    meetings: MeetingActions,
    onAction: (TaskAction) -> Unit,
    onNoticeFix: (NoticeProblem) -> Unit,
    onExport: (ExportFormat) -> Unit,
    onLinkOpen: (String) -> Unit,
    state: ShellState,
    onUpdatesAllow: (() -> Unit)?,
    onTaskClose: () -> Unit,
    onRitualOpen: (Ritual) -> Unit,
    onRitualClose: () -> Unit,
    onCatchUpClose: () -> Unit,
    onSay: (Message) -> Unit,
    atContent: @Composable () -> Unit,
    messageBar: @Composable () -> Unit
) = when (screen) {
    Screen.Intro -> IntroRoute(koinViewModel(), google, onNoticeFix, calendar::connect)

    is Screen.Details -> DetailsRoute(
        viewModel = koinViewModel { parametersOf(TaskId(screen.id)) },
        onAction = onAction,
        onBack = onTaskClose,
        messageBar = messageBar
    )

    Screen.CatchUp -> CatchUpRoute(koinViewModel(), onAction, onCatchUpClose, messageBar)

    is Screen.OfRitual -> when (screen.ritual) {
        Ritual.LOCK_IN -> LockInRoute(
            viewModel = koinViewModel(),
            onAction = onAction,
            onClose = onRitualClose,
            meetingActions = meetings,
            onCalendarFix = calendar::fix,
            messageBar = messageBar
        )

        Ritual.WRAP_UP -> WrapUpRoute(koinViewModel(), onAction, onRitualClose, messageBar)
    }

    is Screen.OfTab -> when (screen.tab) {
        Tab.TODAY -> TodayRoute(
            viewModel = koinViewModel(),
            onAction = onAction,
            onRitualOpen = onRitualOpen,
            onEventOpen = calendar::open,
            onCalendarFix = calendar::fix,
            messageBar = messageBar,
            banner = banner,
            atContent = atContent
        )

        Tab.UPCOMING ->
            UpcomingRoute(koinViewModel(), onAction, meetings, calendar::fix, messageBar)

        Tab.VAULT -> VaultRoute(koinViewModel(), onAction, messageBar)
        Tab.INBOX -> InboxRoute(
            viewModel = koinViewModel(),
            onLinkOpen = onLinkOpen,
            onSettingsOpen = { state.tab = Tab.SETTINGS },
            onDismiss = { text, undo -> onSay(Message(undo = null, onUndo = undo) { text }) },
            messageBar = messageBar
        )

        Tab.SETTINGS ->
            SettingsRoute(
                viewModel = koinViewModel(),
                accountViewModel = koinViewModel(),
                connectionsViewModel = koinViewModel(),
                google = google,
                onCalendarConnect = calendar::connect,
                onCalendarFix = calendar::fix,
                onExport = onExport,
                onLinkOpen = onLinkOpen,
                messageBar = messageBar,
                showsPanelFirst = state.asksForPanel,
                onPanelShow = state::panelIsShown,
                onUpdatesAllow = onUpdatesAllow
            )
    }
}

private fun meetingActions(calendar: CalendarActions, prompts: PromptsViewModel) = MeetingActions(
    onOpen = calendar::open,
    onPrepare = { prompts.addTask(it, isPrep = true) },
    onAnswer = { meeting, isWanted ->
        if (isWanted) prompts.addTask(meeting, isPrep = false)
        calendar.answered(meeting.link.day, asksNextTime = isWanted && meeting.repeats)
    }
)

/** Something on the phone that the user can put right with a tap. */
private class Banner(val text: String, val onClick: () -> Unit, val onClose: (() -> Unit)? = null)

private fun noticeBanner(
    problem: NoticeProblem,
    onFix: (NoticeProblem) -> Unit,
    onClose: (NoticeProblem) -> Unit
) = Banner(NoticeTexts.problem(problem), { onFix(problem) }, onClose = { onClose(problem) })

private fun bannersAbove(
    banners: List<Banner>,
    offer: Offer?,
    onOfferAnswer: (Offer, Boolean) -> Unit
): (@Composable () -> Unit)? {
    if (banners.isEmpty() && offer == null) return null
    return {
        Column {
            for (banner in banners) {
                Notice(
                    text = banner.text,
                    icon = QuestlineIcons.Warning,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = banner.onClick)
                        .padding(bottom = Spacing.l),
                    onClose = banner.onClose
                )
            }
            if (offer != null) {
                OfferCard(
                    offer = offer,
                    onAnswer = { onOfferAnswer(offer, it) },
                    modifier = Modifier.padding(bottom = Spacing.l)
                )
            }
        }
    }
}

/** The entry of [screen], or none. What the screen remembers goes away together with its entry. */
@Composable
private fun entriesOf(
    screen: Screen?,
    content: @Composable (Screen) -> Unit
): List<NavEntry<Screen>> = rememberDecoratedNavEntries(
    backStack = listOfNotNull(screen),
    entryDecorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator()
    ),
    entryProvider = { NavEntry(it) { key -> content(key) } }
)

private const val FADE_MS = 200

private fun fade(): ContentTransform = fadeIn(tween(FADE_MS)) togetherWith fadeOut(tween(FADE_MS))

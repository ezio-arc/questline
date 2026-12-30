package io.github.ezio4518.questline.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val STEP = "step"
private const val SEEN = "seen"
private const val HAS_ASKED = "asked"
private const val IS_ADDED = "added"

/** The notch is what a user of the phone doesn't know yet. */
private val FOR_A_NEW_DEVICE = setOf(IntroStep.NOTCH, IntroStep.PHONE)

/** What the phone allows the app. */
class PhoneCare(val panel: PanelCare, val notices: NoticeCare)

/**
 * @param pages all that this device has.
 * @param hasNotch only a Mac can have one, and it goes away while the lid is closed.
 * @param onLeave hears whether the user did what a page is for, or skipped it.
 */
class OnboardingViewModel(
    private val quests: Quests,
    private val repository: SettingsRepository,
    private val care: PhoneCare,
    private val saved: SavedStateHandle,
    private val onLeave: suspend (IntroStep, isDone: Boolean) -> Unit,
    private val pages: List<IntroStep> = IntroStep.ON_PHONE,
    hasNotch: Flow<Boolean> = flowOf(false),
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val way = Way(saved, pages)
    private val notSaved = MutableStateFlow(false)
    private var leaving: Job? = null

    val state: StateFlow<OnboardingState?> = combine(
        way.step,
        quests.snapshots.map { it.isOfKnownUser }.distinctUntilChanged(),
        repository.settings,
        care.panel.health,
        care.notices.health
    ) { step, isKnown, settings, panel, notices ->
        OnboardingState(step, way.steps(isKnown, step), settings, panel, notices)
    }
        .combine(notSaved) { state, notSaved -> state.copy(notSaved = notSaved) }
        .combine(hasNotch) { state, hasNotch -> state.copy(hasNotch = hasNotch) }
        .asScreenState(viewModelScope, worker)

    fun change(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.update(change) }
    }

    fun turnPanelOn() {
        change { it.copy(panel = it.panel.answered(isOn = true)) }
        if (!care.panel.health.value.isAllowed) care.panel.askToShow()
    }

    fun openBatterySettings() = care.panel.openBatterySettings()

    /** Without this, [loginIs] is about somebody who was signed in before and came to read. */
    fun askedToSignIn() {
        saved[HAS_ASKED] = true
    }

    /** Who brings something along knows the app, and only the device is new. */
    fun loginIs(login: IntroLogin) {
        if (saved.get<Boolean>(HAS_ASKED) != true || !login.isReady) return
        saved[HAS_ASKED] = false
        if (way.step.value != IntroStep.WELCOME) return
        leave(isDone = true) {
            if (quests.snapshots.first().isOfKnownUser) {
                pages.find { it in FOR_A_NEW_DEVICE }
            } else {
                IntroStep.TIERS
            }
        }
    }

    fun next(isDone: Boolean = true) = leave(isDone) {
        val steps = way.steps(isKnown = quests.snapshots.first().isOfKnownUser)
        steps.getOrNull(steps.indexOf(way.step.value) + 1)
    }

    fun skipPictures() = leave(isDone = false) { IntroStep.RHYTHM }

    /** To the page that the user came from, or out for somebody who only came to read. */
    fun back() {
        notSaved.value = false
        val isAtTheStart = !way.goBack()
        if (isAtTheStart && state.value?.isReading == true) change { it.copy(intro = Intro.DONE) }
    }

    /** @param title of the first task. */
    fun finish(title: String) = leave(isDone = true) {
        // It can be there already, when only the end of the pages couldn't be saved.
        if (saved.get<Boolean>(IS_ADDED) != true) {
            val task = NewTask(TaskDetails(title.trim()), quests.today(), Tier.MAIN)
            saved[IS_ADDED] = quests.send(Command.Add(task)) is CommandResult.Saved
        }
        IntroStep.FIRST_TASK.takeIf { saved.get<Boolean>(IS_ADDED) != true }
    }

    /**
     * One at a time, or a second tap would skip a page or add the first task twice.
     *
     * @param next null after the last page, and the same page when something couldn't be saved.
     */
    private fun leave(isDone: Boolean, next: suspend () -> IntroStep?) {
        if (leaving?.isActive == true) return
        leaving = viewModelScope.launch {
            val left = way.step.value
            val then = next()
            val isSecondTry = notSaved.value
            if (!isSecondTry) onLeave(left, isDone)
            val hasLeft = if (then == null) close() else then != left
            if (then != null && hasLeft) way.goTo(then)
            notSaved.value = !hasLeft
        }
    }

    /**
     * The user has seen what there is, so Today offers nothing more and warns of nothing.
     *
     * @return false when it couldn't be saved.
     */
    private suspend fun close(): Boolean {
        val mayShow = care.panel.health.value.isAllowed
        return repository.update {
            it.copy(
                intro = Intro.DONE,
                panel = it.panel.answered(isOn = it.panel.isOn && mayShow),
                calendar = it.calendar.answered(isOn = it.calendar.isOn)
            )
        }
    }
}

/** Where the user is among [pages], and how they came there. */
private class Way(private val saved: SavedStateHandle, private val pages: List<IntroStep>) {
    val step: StateFlow<IntroStep> = saved.getStateFlow(STEP, pages.first())

    private var seen: List<IntroStep>
        get() = saved.get<ArrayList<IntroStep>>(SEEN).orEmpty()
        set(steps) = saved.set(SEEN, ArrayList(steps))

    /** The page for the first task stays while the user is on it, also when a task comes in. */
    fun steps(isKnown: Boolean, at: IntroStep = step.value): List<IntroStep> =
        if (isKnown && at != IntroStep.FIRST_TASK) pages - IntroStep.FIRST_TASK else pages

    fun goTo(next: IntroStep) {
        seen += step.value
        saved[STEP] = next
    }

    /** @return false on the first page. */
    fun goBack(): Boolean {
        val before = seen.lastOrNull() ?: pages.getOrNull(pages.indexOf(step.value) - 1)
        seen = seen.dropLast(1)
        before?.let { saved[STEP] = it }
        return before != null
    }
}

/** Also with an empty list, when there were days before today. */
private val Snapshot.isOfKnownUser: Boolean
    get() = state.tasks.isNotEmpty() || state.records.isNotEmpty()

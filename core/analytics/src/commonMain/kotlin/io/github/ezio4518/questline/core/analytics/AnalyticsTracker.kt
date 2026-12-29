package io.github.ezio4518.questline.core.analytics

import io.github.ezio4518.questline.core.data.CalendarState
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.PanelProblem
import io.github.ezio4518.questline.core.model.PhoneBrand
import io.github.ezio4518.questline.core.rules.Command
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch

private enum class Connection { GRANTED, TURNED_OFF, REVOKED, NO_CALENDAR }

private enum class StepAction { DONE, SKIPPED }

/** Tells [analytics] what happens in the app, for as long as the user agrees to that. */
class AnalyticsTracker(
    private val quests: Quests,
    private val settings: SettingsRepository,
    private val analytics: Analytics
) {
    /** To be called before the first command. A result that nobody listens to is gone. */
    fun startIn(scope: CoroutineScope) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            quests.results.collect { result ->
                if (result is CommandResult.Saved) {
                    val opening = listOfNotNull(settings.firstOpening(result.decision))
                    track(opening + result.decision.events(result.surface))
                }
            }
        }
        scope.launch {
            settings.settings.map { it.shareUsage }.distinctUntilChanged().filterNot { it }
                .collect { analytics.forgetWaiting() }
        }
        scope.launch {
            settings.settings.map { it.wording }.distinctUntilChanged().drop(1).collect { mode ->
                track(
                    listOf(
                        AnalyticsEvent(EventName.WORDING_MODE_CHANGED) { put(Property.MODE, mode) }
                    )
                )
            }
        }
    }

    /**
     * Counts each time that the calendar comes or goes. Android ends the app when the user takes the
     * permission away, so that is counted at each start for as long as it lasts.
     */
    fun watch(calendar: Flow<CalendarState>, scope: CoroutineScope) {
        scope.launch {
            calendar.filter { it.snapshot != CalendarSnapshot.Reading }
                .distinctUntilChangedBy { it.connection }
                .withIndex()
                .filter { (index, state) -> index > 0 || state.connection == Connection.REVOKED }
                .collect { (_, state) ->
                    val event = AnalyticsEvent(EventName.CALENDAR_CONNECTED) {
                        state.connection?.let { put(Property.STATE, it) }
                        put(Property.CALENDARS_COUNT, state.chosen.size)
                    }
                    track(listOf(event))
                }
        }
    }

    /** @param firstActionMs how long the user looked before doing something, or null for nothing. */
    suspend fun panelVisited(firstActionMs: Int?) = track(
        listOf(
            AnalyticsEvent(EventName.PANEL_OPENED) {
                firstActionMs?.let { put(Property.TIME_TO_FIRST_ACTION_MS, it) }
                put(Property.CLOSED_WITHOUT_ACTION, firstActionMs == null)
            }
        )
    )

    suspend fun panelHasProblem(problem: PanelProblem, brand: PhoneBrand) = track(
        listOf(
            AnalyticsEvent(EventName.PANEL_HEALTH_ISSUE) {
                put(Property.REASON, problem)
                put(Property.DEVICE_BRAND, brand)
            }
        )
    )

    /** The user left a page of the first start, or of a second look at it from Settings. */
    suspend fun introStepLeft(step: IntroStep, isDone: Boolean) {
        val isRepeated = settings.settings.first().intro == Intro.OPEN_AGAIN
        val event = AnalyticsEvent(EventName.ONBOARDING_STEP) {
            put(Property.STEP, step)
            put(Property.ACTION, if (isDone) StepAction.DONE else StepAction.SKIPPED)
            put(Property.REPEATED, isRepeated)
        }
        track(listOf(event))
    }

    /**
     * The user sees Catch-up. The day can also open where there is no room for it.
     *
     * @param missedDays null when nobody knows.
     */
    suspend fun catchUpShown(missedDays: Int?, tasks: Int) = track(
        listOf(
            AnalyticsEvent(EventName.CATCHUP_SHOWN) {
                missedDays?.let { put(Property.DAYS_MISSED, it) }
                put(Property.ITEMS_COUNT, tasks)
            }
        )
    )

    suspend fun noticeSent(kind: NoticeKind) = trackNotice(EventName.NOTICE_SENT, kind)

    /** @param kind of the notification that led into the app. Its buttons count as commands. */
    suspend fun noticeOpened(kind: NoticeKind) = trackNotice(EventName.NOTICE_OPENED, kind)

    /** It wasn't sent, because the day had enough of them. */
    suspend fun noticeCapped(kind: NoticeKind) = trackNotice(EventName.NOTICE_CAPPED, kind)

    private suspend fun trackNotice(name: EventName, kind: NoticeKind) =
        track(listOf(AnalyticsEvent(name) { put(Property.KIND, kind) }))

    internal suspend fun track(events: List<AnalyticsEvent>) {
        if (events.isNotEmpty() && settings.settings.first().shareUsage) {
            events.forEach(analytics::track)
        }
    }
}

/**
 * Only the first one of a day on this device. The day state of the rules can't tell which one that
 * is, because it follows the user to other devices.
 */
private suspend fun SettingsRepository.firstOpening(decision: Decision): AnalyticsEvent? {
    val now = settings.first()
    val isCounted = !now.shareUsage || now.openingCountedOn == decision.today
    if (decision.command != Command.OpenApp || isCounted) return null
    val isNoted = update { it.copy(openingCountedOn = decision.today) }
    return if (isNoted) AnalyticsEvent(EventName.APP_OPENED) else null
}

private val CalendarState.connection: Connection?
    get() = when (val now = snapshot) {
        CalendarSnapshot.Reading -> null
        CalendarSnapshot.Off -> Connection.TURNED_OFF
        is CalendarSnapshot.Connected -> Connection.GRANTED
        is CalendarSnapshot.Broken -> when (now.problem) {
            CalendarProblem.NOT_ALLOWED -> Connection.REVOKED
            CalendarProblem.NO_CALENDAR -> Connection.NO_CALENDAR
        }
    }

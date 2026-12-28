package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.PhoneCalendar
import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarInfo
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.NoticeHealth
import io.github.ezio4518.questline.core.model.PanelHealth
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SessionStore
import io.github.ezio4518.questline.feature.shell.CalendarActions
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

// Ports without a Mac side. The settings hide what depends on them.

internal object NoSession : SessionStore {
    override suspend fun read(): Session? = null
    override suspend fun write(session: Session?) = Unit
}

internal object NoStops : StopSource {
    override val stopped: Flow<Set<Stoppable>> = flowOf(emptySet())
    override suspend fun refresh() = true
}

internal object NoCalendar : PhoneCalendar, CalendarActions {
    override fun changes(): Flow<Unit> = emptyFlow()
    override suspend fun calendars(): List<CalendarInfo>? = null
    override suspend fun events(
        calendars: Set<CalendarId>,
        from: Instant,
        to: Instant
    ): List<EventItem>? = null

    override fun connect() = Unit
    override fun fix(problem: CalendarProblem) = Unit
    override fun open(event: EventLink) = Unit
    override fun answered(event: EventId) = Unit
}

internal object NoNotices : NoticeCare {
    override val health = MutableStateFlow(NoticeHealth())
    override fun check() = Unit
    override fun openNotificationSettings() = Unit
    override fun openAlarmSettings() = Unit
}

/** The edge panel is for phones. */
internal object NoEdgePanel : PanelCare {
    override val health = MutableStateFlow(PanelHealth())
    override fun check() = Unit
    override fun askToShow() = Unit
    override fun openBatterySettings() = Unit
}

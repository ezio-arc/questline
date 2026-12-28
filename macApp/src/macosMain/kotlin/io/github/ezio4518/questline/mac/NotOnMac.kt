package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.Analytics
import io.github.ezio4518.questline.core.analytics.AnalyticsEvent
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.model.PanelHealth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** For an app that was built from the code. Its events are only read in the Terminal. */
internal object ConsoleAnalytics : Analytics {
    override fun track(event: AnalyticsEvent) = println("EVENT $event")
}

/** For an app that was built from the code, which doesn't talk to PostHog. */
internal object NoStops : StopSource {
    override val stopped: Flow<Set<Stoppable>> = flowOf(emptySet())
    override suspend fun refresh() = true
}

/** The edge panel is for phones. */
internal object NoEdgePanel : PanelCare {
    override val health = MutableStateFlow(PanelHealth())
    override fun check() = Unit
    override fun askToShow() = Unit
    override fun openBatterySettings() = Unit
}

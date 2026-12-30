package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * What Today says about them. Only a user with a reminder, or with a notice before meetings, has
 * something to lose. A problem that the user closed is said again only after it was over.
 */
fun NoticeCare.problems(quests: Quests, settings: SettingsRepository): Flow<NoticeProblem?> =
    combine(quests.snapshots, settings.settings, health) { snapshot, settings, health ->
        val reminds = NoticeKind.REMINDER !in settings.mutedNotices &&
            snapshot.state.tasks.any { it.hasReminder }
        val closed = settings.closedNoticeProblem
        val isOver = health.isKnown && closed != null && closed != health.problem
        Said(health.problem.takeIf { it != closed && (reminds || settings.saysEvents) }, isOver)
    }.distinctUntilChanged().onEach { said ->
        if (said.closedIsOver) settings.update { it.copy(closedNoticeProblem = null) }
    }.map { it.problem }.distinctUntilChanged()

suspend fun SettingsRepository.closeBanner(problem: NoticeProblem) =
    update { it.copy(closedNoticeProblem = problem) }

private data class Said(val problem: NoticeProblem?, val closedIsOver: Boolean)

private val Task.hasReminder: Boolean
    get() = status == TaskStatus.Open && plannedDate != null && reminderTime != null

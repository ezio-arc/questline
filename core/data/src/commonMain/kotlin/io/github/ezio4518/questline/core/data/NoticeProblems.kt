package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Only a user with a reminder, or with a notice before meetings, has something to lose. */
fun NoticeCare.problems(quests: Quests, settings: SettingsRepository): Flow<NoticeProblem?> =
    combine(quests.snapshots, settings.settings, health) { snapshot, settings, health ->
        val reminds = NoticeKind.REMINDER !in settings.mutedNotices &&
            snapshot.state.tasks.any { it.hasReminder }
        health.problem.takeIf { reminds || settings.saysEvents }
    }.distinctUntilChanged()

private val Task.hasReminder: Boolean
    get() = status == TaskStatus.Open && plannedDate != null && reminderTime != null

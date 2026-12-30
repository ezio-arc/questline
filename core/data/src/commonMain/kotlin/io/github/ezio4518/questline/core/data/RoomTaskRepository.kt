package io.github.ezio4518.questline.core.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import io.github.ezio4518.questline.core.model.ChecklistItem
import io.github.ezio4518.questline.core.model.DayState
import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.AddPush
import io.github.ezio4518.questline.core.rules.CloseDay
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.DeleteItem
import io.github.ezio4518.questline.core.rules.DeleteTask
import io.github.ezio4518.questline.core.rules.Effect
import io.github.ezio4518.questline.core.rules.RemovePush
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.SaveDay
import io.github.ezio4518.questline.core.rules.SaveItem
import io.github.ezio4518.questline.core.rules.SaveTask
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.rules.after
import io.github.ezio4518.questline.core.rules.decide
import io.github.ezio4518.questline.core.rules.undo
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [TaskRepository] on the phone's own database. */
internal class RoomTaskRepository(private val database: QuestlineDatabase) : TaskRepository {
    private val taskDao = database.taskDao()
    private val dayDao = database.dayDao()

    override val state: Flow<State> = database.invalidationTracker
        .createFlow(TASK, CHECKLIST_ITEM, DAY_STATE, DAY_RECORD)
        .map { database.withReadTransaction { read() } }
        .distinctUntilChanged()

    override fun pushHistory(id: TaskId): Flow<List<PushEvent>> =
        taskDao.pushHistory(id.value).distinctUntilChanged()
            .map { pushes -> pushes.map { it.toModel() } }

    override suspend fun run(command: Command, settings: Settings, context: RuleContext): Decision =
        database.withWriteTransaction {
            val before = read().copy(settings = settings)
            val effects = decide(before, command, context)
            for (change in effects.filterIsInstance<Effect.Change>()) {
                save(change, context.now.instant, isByUser = command is Command.ByUser)
            }
            Decision(command, before, effects, context.now.today)
        }

    override suspend fun save(changes: List<Effect.Change>, at: Instant) =
        database.withWriteTransaction { changes.forEach { save(it, at) } }

    override suspend fun undo(decision: Decision, at: Instant) = database.withWriteTransaction {
        val after = decision.before.after(decision.effects)
        for (change in undo(decision.before, decision.effects)) {
            when (change) {
                is SaveTask -> restore(change.task, after, at)
                is SaveItem -> restore(change.item, after, at)
                is SaveDay -> restore(change.day, after)
                else -> save(change, at)
            }
        }
    }

    // A sync can come between a change and its Undo. What it brought stays, so each of these takes
    // only the change back and doesn't write the whole old row.

    private suspend fun restore(task: Task, after: State, at: Instant) {
        val old = task.toEntity(at)
        val stored = taskDao.anyTask(old.id)
        val changed = after.tasks.find { it.id == task.id }?.toEntity(at)
        val row = stored?.let {
            TaskEntity.serializer().replay(from = changed, to = old, onto = it, TASK_GROUPS)
        }
        taskDao.save((row ?: old).copy(updatedAt = at).stamped(stored, isByUser = true))
    }

    private suspend fun restore(item: ChecklistItem, after: State, at: Instant) {
        val old = item.toEntity(at)
        val changed = after.checklist.find { it.id == item.id }?.toEntity(at)
        val row = taskDao.anyItem(old.id)?.let {
            ChecklistItemEntity.serializer().replay(from = changed, to = old, onto = it)
        }
        taskDao.save((row ?: old).copy(updatedAt = at))
    }

    private suspend fun restore(day: DayState, after: State) {
        val old = day.toEntity()
        val row = dayDao.state()?.let {
            DayStateEntity.serializer().replay(from = after.day.toEntity(), to = old, onto = it)
        }
        dayDao.save(row ?: old)
    }

    /** Leaves out what was closed long ago. No rule asks for it, and there is more of it each day. */
    private suspend fun read(): State {
        val day = dayDao.state()?.toModel() ?: DayState()
        val since = day.keepsClosedSince()
        return State(
            tasks = taskDao.tasksInUse(since).map { it.toModel() },
            checklist = taskDao.checklistInUse(since).map { it.toModel() },
            day = day,
            records = dayDao.records().map { it.toModel() }
        )
    }

    private suspend fun save(change: Effect.Change, now: Instant, isByUser: Boolean = true) =
        when (change) {
            is SaveTask -> {
                val old = taskDao.anyTask(change.task.id.value)
                taskDao.save(change.task.toEntity(now).stamped(old, isByUser))
            }
            is DeleteTask -> taskDao.deleteTask(change.id.value, now)
            is AddPush -> taskDao.save(change.push.toEntity(now))
            is RemovePush -> taskDao.deletePush(change.id.value, now)
            is SaveItem -> taskDao.save(change.item.toEntity(now))
            is DeleteItem -> taskDao.deleteItem(change.id.value, now)
            is SaveDay -> dayDao.save(change.day.toEntity())
            is CloseDay -> dayDao.save(change.record.toEntity())
        }
}

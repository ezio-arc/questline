package io.github.ezio4518.questline.feature.prompts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.EventDay
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.day
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.rules.after
import io.github.ezio4518.questline.core.rules.undoStillFits
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.feature.components.Cheer
import io.github.ezio4518.questline.feature.components.MeetingState
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Carries out what the user does to a task on any screen, asks when the rules need an answer, and
 * says what happened.
 *
 * [saved] outlives the app being closed by the system, so an open question comes back with it.
 *
 * @param surface who this one speaks for. It stays silent about what another surface did. Only the
 * app also tells about a failure of one that can't speak.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PromptsViewModel(
    private val quests: Quests,
    private val saved: SavedStateHandle,
    private val surface: Surface,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val preparing = mutableSetOf<EventLink>()

    /** Each with the decision that made its task, once that is saved. */
    private val answered = mutableMapOf<EventLink, Decision?>()
    private val mutableMessage = MutableStateFlow<Message?>(null)

    val message: StateFlow<Message?> = mutableMessage.asStateFlow()

    private val mutableCheers = MutableSharedFlow<Cheer>(extraBufferCapacity = CHEERS)

    /** Only for a screen that is there at that moment. An old success is not celebrated later. */
    val cheers: SharedFlow<Cheer> = mutableCheers.asSharedFlow()

    /** The task whose details are open. */
    val openTask: StateFlow<String?> = saved.getStateFlow(OPEN, null)

    /**
     * Final Boss comes from the task itself. It is there again after a restart, and it can't be
     * closed without a choice. The calendar opens above it, and closing that leads back to it.
     */
    val prompt: StateFlow<Prompt?> = combine(
        quests.snapshots,
        saved.getStateFlow<String?>(PICKING, null),
        saved.getStateFlow<String?>(CONFIRMING, null),
        saved.getStateFlow<String?>(LEAVING, null)
    ) { snapshot, picking, confirming, leaving ->
        snapshot.pickDate(picking)
            ?: snapshot.confirmPush(confirming)
            ?: snapshot.whichOnes(leaving)
            ?: snapshot.finalBoss()
    }
        .distinctUntilChanged()
        .flatMapLatest { if (it is Prompt.FinalBoss) it.withHistory(quests) else flowOf(it) }
        .asScreenState(viewModelScope, worker)

    init {
        viewModelScope.launch { quests.results.collect(::react) }
        viewModelScope.launch { saved.closeOld(PICKING, Snapshot::pickDate) }
        viewModelScope.launch { saved.closeOld(CONFIRMING, Snapshot::confirmPush) }
        viewModelScope.launch { saved.closeOld(LEAVING, Snapshot::whichOnes) }
    }

    fun act(action: TaskAction) {
        when (action) {
            is TaskAction.Open -> saved[OPEN] = action.id.value
            is TaskAction.ChangeDone ->
                send(if (action.done) Command.Complete(action.id) else Command.Reopen(action.id))

            is TaskAction.Push -> send(Command.Push(action.id, toMain = action.toMain))
            is TaskAction.PlanToday ->
                viewModelScope.launch {
                    quests.sendForToday(surface) { Command.PickDate(action.id, it) }
                }

            is TaskAction.PickDate -> saved[PICKING] = action.id.value
            is TaskAction.PlanFor -> send(Command.PickDate(action.id, action.date))

            is TaskAction.SendToVault -> send(Command.SendToVault(action.id))
            is TaskAction.Move ->
                send(Command.Move(action.id, action.tier, action.below, action.step != null))

            is TaskAction.Duplicate -> send(Command.Duplicate(action.id))
            is TaskAction.Delete -> send(Command.Delete(action.id))
        }
    }

    /** A task for the day of [meeting], to get ready for it or in its place. */
    fun addTask(meeting: MeetingState, isPrep: Boolean) {
        // The question stays on the screen until the calendar was read again.
        val taken = if (isPrep) preparing else answered.keys
        if (meeting.link in taken) return
        if (isPrep) preparing += meeting.link else answered[meeting.link] = null
        viewModelScope.launch {
            val title = if (isPrep) CalendarTexts.prep(meeting.title) else meeting.title
            if (isPrep && quests.snapshots.first().isPrepared(meeting, title)) {
                preparing -= meeting.link
                mutableMessage.value = Message(undo = null) { CalendarTexts.HAS_PREP }
                return@launch
            }
            val result = quests.sendForToday(surface) { today ->
                Command.Add(
                    NewTask(
                        details = TaskDetails(title.asTitle()),
                        plannedDate = maxOf(meeting.date, today),
                        tier = if (isPrep) Tier.MAIN else Tier.SIDE,
                        linkedEventId = meeting.link.id
                    )
                )
            }
            when {
                isPrep || result is CommandResult.Failed -> taken -= meeting.link
                result is CommandResult.Saved -> answered[meeting.link] = result.decision
            }
        }
    }

    /** Closes every question that is not Final Boss. Final Boss goes only with its task. */
    fun answer(answer: PromptAnswer) {
        saved[PICKING] = null
        saved[CONFIRMING] = null
        saved[LEAVING] = null
        when (answer) {
            is PromptAnswer.Push -> send(Command.Push(answer.id, confirmed = true))
            is PromptAnswer.Leave -> send(answer.wayOut.command(answer.id, answer.which))
            is PromptAnswer.Date -> send(Command.PickDate(answer.id, answer.date))
            is PromptAnswer.Choose -> decide(answer.id, answer.choice)
            PromptAnswer.Close -> Unit
        }
    }

    private fun decide(id: TaskId, choice: FinalBossChoice) = when (choice) {
        FinalBossChoice.DO_IT_TODAY -> send(Command.DoItToday(id))
        FinalBossChoice.PICK_DATE -> act(TaskAction.PickDate(id))
        FinalBossChoice.SEND_TO_VAULT -> send(Command.SendToVault(id))
        FinalBossChoice.LET_GO -> send(Command.LetGo(id))
    }

    fun closeTask() {
        saved[OPEN] = null
    }

    /** @param onAskAgain gets the day that has no task any more, though the user wanted one. */
    fun undo(message: Message, onAskAgain: (EventDay) -> Unit = {}) {
        forget(message)
        message.onUndo?.invoke()
        val decision = message.undo ?: return
        val event = answered.entries.find { it.value == decision }?.key
        event?.let(answered::remove)
        viewModelScope.launch {
            if (quests.undo(decision, surface) && event != null) onAskAgain(event.day)
        }
    }

    /** For what a screen did without a command. */
    fun say(message: Message) {
        mutableMessage.value = message
    }

    /** A newer message stays. */
    fun forget(message: Message) {
        mutableMessage.compareAndSet(message, null)
    }

    private fun send(command: Command) {
        viewModelScope.launch { quests.send(command, surface) }
    }

    private fun react(result: CommandResult) {
        val isLeftToUs =
            result is CommandResult.Failed && !result.surface.canSpeak && surface == Surface.APP
        val isOurs = result.surface == surface || isLeftToUs
        val decision = (result as? CommandResult.Saved)?.decision
        if (isOurs && decision != null) saved.follow(decision)

        if (isOurs) decision?.cheer()?.let(mutableCheers::tryEmit)

        val news = if (decision == null) notSaved() else decision.message()
        val undo = mutableMessage.value?.undo
        if (isOurs && news != null) {
            mutableMessage.value = news
        } else if (decision != null && undo != null && decision.changesTasks()) {
            val now = decision.before.after(decision.effects)
            val stillFits = undoStillFits(undo.before, undo.effects, decision.effects, now)
            if (!stillFits) mutableMessage.value = null
        }
    }

    /** Or the question would come up again as soon as its task is open again. */
    private suspend fun SavedStateHandle.closeOld(
        key: String,
        question: Snapshot.(String?) -> Prompt?
    ) {
        getStateFlow<String?>(key, null).collectLatest { id ->
            if (id != null) {
                quests.snapshots.first { it.question(id) == null }
                set(key, null)
            }
        }
    }

    private companion object {
        const val CHEERS = 8
    }
}

private fun Prompt.FinalBoss.withHistory(quests: Quests): Flow<Prompt> =
    quests.pushHistory(id).map { copy(since = it.startOfLast(pushCount)) }

private fun Snapshot.isPrepared(meeting: MeetingState, title: String): Boolean = state.tasks.any {
    it.linkedEventId == meeting.link.id && it.status == TaskStatus.Open &&
        it.plannedDate == maxOf(meeting.date, now.today) && it.title == title.asTitle()
}

private fun String.asTitle(): String = take(Task.MAX_TITLE_LENGTH)

/** A task that is saved as it was changes nothing. */
private fun Decision.changesTasks(): Boolean = before.after(effects) != before

private fun notSaved() = Message(undo = null) { it.notSaved }

private fun Snapshot.open(id: String?): Task? =
    state.tasks.find { it.id.value == id && it.status == TaskStatus.Open }

private fun Snapshot.pickDate(id: String?): Prompt? = open(id)?.let {
    Prompt.PickDate(it.id, planned = maxOf(it.plannedDate ?: now.today, now.today), now.today)
}

/** Only a task that is due can be pushed. */
private fun Snapshot.confirmPush(id: String?): Prompt? =
    open(id)?.takeIf { task -> task.plannedDate?.let { it <= now.today } ?: false }
        ?.let { Prompt.ConfirmPush(it.id, it.title) }

private fun Snapshot.finalBoss(): Prompt? = state.tasks
    .filter { it.needsDecision && it.status == TaskStatus.Open }
    .minByOrNull { it.createdAt }
    ?.let { Prompt.FinalBoss(it.id, it.title, it.pushCount, since = null, now.today) }

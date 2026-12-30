package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.ChecklistItem
import io.github.ezio4518.questline.core.model.ChecklistItemId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plays random weeks and checks what must hold on every one of them. */
class AnyDayTest {
    private val texts = listOf("a", "a !", "a ?", "a tmrw", "a fri !", "a every day", "a every mon")

    @Test
    fun whateverTheUserDoesTheRulesHold() {
        repeat(200) { seed ->
            val random = Random(seed)
            var state = State()
            var offset = 0
            repeat(60) { step ->
                if (random.nextInt(4) == 0) offset += random.nextInt(1, 4)
                val command = randomCommand(random, state, offset)
                // Ids must differ between steps, as real ones do.
                val now = context(offset).now
                var ids = 0
                val context = RuleContext(now) { "$step-${++ids}" }

                val effects = decide(state, command, context)
                val next = state.after(effects)

                val label = "seed $seed, step $step, $command"
                checkRanks(next, label)
                checkCounts(state, next, label)
                checkSeries(next, label)
                checkLeaving(state, command, effects, offset, label)
                checkChecklists(next, label)
                checkUndo(state, command, effects, label)
                checkDay(next, command, context, label)
                checkLateUndo(random, state, effects, next to offset, label)
                state = next
            }
        }
    }

    private fun randomCommand(random: Random, state: State, offset: Int): Command {
        val id = state.tasks.randomOrNull(random)?.id
        val new = Command.Add(parseQuickAdd(texts.random(random), day(offset)).toNewTask())
        if (id == null) return new
        val item = state.checklist.randomOrNull(random)?.id ?: ChecklistItemId("none")
        val which = (Occurrences.entries + null).random(random)
        return listOf(
            new,
            Command.StartDay,
            Command.OpenApp,
            Command.Complete(id),
            Command.Reopen(id),
            Command.Push(id, confirmed = random.nextBoolean()),
            Command.PickDate(id, day(offset + random.nextInt(3))),
            Command.SendToVault(id, which),
            Command.DoItToday(id),
            Command.LetGo(id, which),
            Command.Move(id, Tier.entries.random(random), state.tasks.random(random).id),
            Command.Edit(id) { TaskDetails("b", estimateMin = 30) },
            Command.AddItem(id, "c"),
            Command.TickItem(item, done = random.nextBoolean()),
            Command.RemoveItem(item),
            Command.Duplicate(id),
            Command.Delete(id, which)
        ).random(random)
    }

    private fun checkRanks(state: State, label: String) {
        // The Vault is one list for all tiers.
        val lists = state.tasks.groupBy { task ->
            task.plannedDate to if (task.plannedDate == null) null else task.tier
        }
        for ((list, tasks) in lists) {
            val open = tasks.filter { it.status == TaskStatus.Open }
            assertEquals(open.size, open.distinctBy { it.rank }.size, "$label, ranks of $list")
        }
    }

    private fun checkCounts(before: State, after: State, label: String) {
        for (task in after.tasks) {
            val old = before.find(task.id)?.pushCount ?: 0
            assertTrue(task.pushCount <= old + 1, "$label, $task climbed twice")
            assertTrue(task.repeatRule == null || task.pushCount == 0, "$label, $task repeats")
        }
    }

    private fun checkSeries(state: State, label: String) {
        val open = state.tasks.filter { it.status == TaskStatus.Open && it.repeatRule != null }
        val series = open.groupBy { task ->
            generateSequence(task) { it.repeatOf?.let(state::find) }.last().id
        }
        for ((first, tasks) in series) {
            assertEquals(1, tasks.size, "$label, series of $first")
        }
    }

    private fun checkLeaving(
        before: State,
        command: Command,
        effects: List<Effect>,
        offset: Int,
        label: String
    ) {
        val id = when (command) {
            is Command.SendToVault -> command.id
            is Command.LetGo -> command.id
            is Command.Delete -> command.id
            else -> return
        }
        val task = before.openTask(id)?.takeIf { it.repeatRule != null } ?: return
        val left = before.after(effects).tasks
            .filter { it.id.value.substringBefore('~') == id.value.substringBefore('~') }
            .filter { it.status == TaskStatus.Open && it.repeatRule != null }
        when ((command as Command.Leaving).which) {
            null -> assertTrue(AskWhichOnes(listOf(id)) in effects && task in left, label)
            Occurrences.ALL -> assertEquals(emptyList(), left, label)
            Occurrences.ONLY_THIS -> {
                val next = task.dayOfNext(day(offset))
                assertEquals(listOf(next), left.map { it.plannedDate }, label)
            }
        }
    }

    private fun checkChecklists(state: State, label: String) {
        for ((id, items) in state.checklist.groupBy { it.taskId }) {
            assertTrue(state.find(id) != null, "$label, items without a task")
            assertTrue(items.size <= ChecklistItem.MAX_PER_TASK, "$label, too many items")
        }
    }

    private fun checkUndo(before: State, command: Command, effects: List<Effect>, label: String) {
        if (command == Command.StartDay || command == Command.OpenApp) return
        val undone = before.after(effects).after(undo(before, effects))
        assertEquals(before.tasks.toSet(), undone.tasks.toSet(), label)
        assertEquals(before.pushes, undone.pushes, label)
        assertEquals(before.day, undone.day, label)
        assertEquals(before.checklist.toSet(), undone.checklist.toSet(), label)
    }

    /** The user does something else before the tap on Undo. */
    private fun checkLateUndo(
        random: Random,
        before: State,
        effects: List<Effect>,
        nextAndOffset: Pair<State, Int>,
        label: String
    ) {
        val (next, offset) = nextAndOffset
        val second = randomCommand(random, next, offset)
        var ids = 0
        val context = RuleContext(context(offset).now) { "$label-late-${++ids}" }
        val later = decide(next, second, context)
        val now = next.after(later)
        if (!undoStillFits(before, effects, later, now)) return

        val undone = now.after(undo(before, effects))
        checkSeries(undone, "$label, then $second")
        checkChecklists(undone, "$label, then $second")
        for (change in later.filterIsInstance<SaveTask>()) {
            assertEquals(change.task, undone.find(change.task.id), "$label, then $second")
        }
    }

    private fun checkDay(state: State, command: Command, context: RuleContext, label: String) {
        if (command != Command.OpenApp) return
        assertEquals(emptyList(), decide(state, Command.OpenApp, context), "$label, ran twice")
        assertTrue(state.tasks.none { it.isLeftFromBefore(context.now.today) }, label)
    }
}

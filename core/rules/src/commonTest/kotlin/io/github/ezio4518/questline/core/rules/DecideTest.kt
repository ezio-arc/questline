package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.ChecklistItemId
import io.github.ezio4518.questline.core.model.DayRecord
import io.github.ezio4518.questline.core.model.DayState
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class DecideTest {
    private val openedToday = DayState(lastRolloverDate = TODAY, lastActiveDate = TODAY)

    private fun state(vararg tasks: Task) = State(tasks.toList(), day = openedToday)

    private fun State.run(command: Command, offset: Int = 0) =
        after(decide(this, command, context(offset)))

    private fun State.shownBy(command: Command) =
        decide(this, command, context()).filterIsInstance<Effect.Show>()

    private val a = TaskId("a")
    private val daily = RepeatRule(DayOfWeek.entries.toSet())
    private val finalBoss = task("a", Tier.MAIN)
        .copy(pushCount = 3, needsDecision = true, overdue = true)

    /** The outcome table of the product spec, section 5. */
    @Test
    fun theOutcomeComparesWithTheDueDate() {
        val table = mapOf(
            null to Outcome.ON_TIME,
            day(1) to Outcome.EARLY,
            TODAY to Outcome.ON_TIME,
            day(-1) to Outcome.LATE
        )
        for ((due, expected) in table) {
            val state = state(task("a").copy(dueDate = due))
            val effects = decide(state, Command.Complete(a), context())

            assertTrue(CelebrateDone(a, expected, doneToday = 1) in effects, "due $due")
            assertEquals(
                TaskStatus.Done(context().now.instant, expected),
                state.after(effects).task("a").status
            )
        }
    }

    @Test
    fun theWinsOfTodayAreCounted() {
        val done = { day: Int -> TaskStatus.Done(context(day).now.instant, Outcome.ON_TIME) }
        val state = state(
            task("a"),
            task("earlier").copy(status = done(0)),
            task("yesterday").copy(status = done(-1))
        )

        val shown = state.shownBy(Command.Complete(a))

        assertEquals(2, shown.filterIsInstance<CelebrateDone>().single().doneToday)
    }

    @Test
    fun whatIsFinishedOutsideIsDoneWithoutACelebration() {
        val repeating = task("a").copy(repeatRule = daily)
        val state = state(repeating)
        val effects = decide(state, Command.FinishedOutside(a), context())

        assertTrue(effects.all { it is SaveTask })
        val after = state.after(effects)
        assertEquals(
            TaskStatus.Done(context().now.instant, Outcome.ON_TIME),
            after.task("a").status
        )
        assertEquals(2, after.tasks.size)

        assertEquals(emptyList(), decide(after, Command.FinishedOutside(a), context()))
        assertEquals(emptyList(), decide(after, Command.FinishedOutside(TaskId("x")), context()))
    }

    @Test
    fun whatWasFinishedOutsideInTimeIsNotLate() {
        val state = state(task("a").copy(dueDate = day(-1)))
        fun outcomeFor(at: Instant?): TaskStatus =
            state.after(decide(state, Command.FinishedOutside(a, at), context())).task("a").status

        val now = context().now.instant
        assertEquals(TaskStatus.Done(now, Outcome.ON_TIME), outcomeFor(now - 1.days))
        assertEquals(TaskStatus.Done(now, Outcome.LATE), outcomeFor(now))
        assertEquals(TaskStatus.Done(now, Outcome.LATE), outcomeFor(now + 9.days))
        assertEquals(TaskStatus.Done(now, Outcome.LATE), outcomeFor(null))
    }

    @Test
    fun aTaskCanBringItsId() {
        val effects =
            decide(state(), Command.Add(NewTask(TaskDetails("Gym"), TODAY, id = a)), context())
        assertEquals(listOf(a), effects.filterIsInstance<SaveTask>().map { it.task.id })
    }

    @Test
    fun quickAddLandsAtTheBottomOfSideQuest() {
        val state = state(task("a")).run(
            Command.Add(parseQuickAdd("gym 7am 30m", TODAY).toNewTask())
        )

        assertEquals(listOf("a", "new-0-1"), state.ids(Tier.SIDE, TODAY))
        val gym = state.task("new-0-1")
        assertEquals("gym", gym.title)
        assertEquals(LocalTime(7, 0), gym.reminderTime)
        assertEquals(30, gym.estimateMin)
    }

    @Test
    fun aWrongTaskIsRefusedAndNotACrash() {
        val table = mapOf(
            NewTask(TaskDetails(" "), TODAY) to Refusal.TITLE_BLANK,
            NewTask(TaskDetails("x".repeat(141)), TODAY) to Refusal.TITLE_TOO_LONG,
            NewTask(TaskDetails("a", "x".repeat(20_001)), TODAY) to Refusal.NOTES_TOO_LONG,
            NewTask(TaskDetails("a", estimateMin = 4), null) to Refusal.ESTIMATE_OUT_OF_RANGE,
            NewTask(TaskDetails("a", estimateMin = 481), null) to Refusal.ESTIMATE_OUT_OF_RANGE,
            NewTask(TaskDetails("a"), day(-1)) to Refusal.DATE_IN_PAST
        )
        for ((new, reason) in table) {
            assertEquals(
                listOf<Effect>(Refuse(reason)),
                decide(state(), Command.Add(new), context())
            )
        }
        assertEquals(
            listOf<Effect>(Refuse(Refusal.TITLE_BLANK)),
            decide(state(task("a")), Command.Edit(a) { TaskDetails("") }, context())
        )
    }

    @Test
    fun eachFinalBossChoiceEndsTheQuestion() {
        val today = state(finalBoss, task("b", Tier.MAIN).copy(rank = Rank("a")))
            .run(Command.DoItToday(a))
        assertEquals(listOf("a", "b"), today.ids(Tier.MAIN, TODAY))
        assertEquals(3, today.task("a").pushCount)

        val picked = state(finalBoss).run(Command.PickDate(a, day(3)))
        assertEquals(day(3), picked.task("a").plannedDate)
        assertEquals(0, picked.task("a").pushCount)
        assertEquals(Tier.MAIN, picked.task("a").tier)

        val vault = state(finalBoss).run(Command.SendToVault(a))
        assertNull(vault.task("a").plannedDate)
        assertEquals(0, vault.task("a").pushCount)

        val dropped = state(finalBoss).run(Command.LetGo(a))
        assertEquals(TaskStatus.Dropped(context().now.instant), dropped.task("a").status)

        for (state in listOf(today, picked, vault, dropped)) {
            assertFalse(state.task("a").needsDecision)
        }
        assertFalse(picked.task("a").overdue)
        assertFalse(vault.task("a").overdue)
    }

    @Test
    fun finalBossCanNotBeDodged() {
        val moves = listOf(Command.Push(a, confirmed = true), Command.Move(a, Tier.BONUS, null))
        for (command in moves) {
            assertEquals(listOf<Effect>(AskFinalBoss(a)), state(finalBoss).shownBy(command))
            assertEquals(TODAY, state(finalBoss).run(command).task("a").plannedDate)
        }
    }

    @Test
    fun aTaskKeptForTodayAsksAgainOnTheNextPush() {
        val kept = state(finalBoss).run(Command.DoItToday(a))

        assertEquals(listOf<Effect>(AskFinalBoss(a)), kept.shownBy(Command.Push(a)))
        assertEquals(emptyList(), decide(kept, Command.DoItToday(a), context()))
    }

    @Test
    fun theVaultComesBackAsSideQuest() {
        val state = state(task("b"), task("a", Tier.MAIN))
            .run(Command.SendToVault(a)).run(Command.PickDate(a, TODAY))

        assertEquals(listOf("b", "a"), state.ids(Tier.SIDE, TODAY))
        assertEquals(
            listOf<Effect>(Refuse(Refusal.DATE_IN_PAST)),
            state.shownBy(Command.PickDate(a, day(-1)))
        )
    }

    @Test
    fun aTierTypedInTheVaultIsKept() {
        val passport = parseQuickAdd("renew passport !", TODAY).toNewTaskForVault()
        val state = state().run(Command.Add(passport))
            .run(Command.PickDate(TaskId("new-0-1"), TODAY))

        assertEquals(Tier.MAIN, state.tasks.single().tier)
    }

    @Test
    fun whatCameLastIsOnTopOfTheVault() {
        val state = state(task("old", Tier.MAIN), task("first"), task("second", Tier.BONUS))
            .run(Command.SendAllToVault(listOf(TaskId("first"), TaskId("second"))))
            .run(Command.Add(NewTask(TaskDetails("typed"), plannedDate = null)))
            .run(Command.SendToVault(TaskId("old")))

        assertEquals(
            listOf("old", "new-0-1", "first", "second"),
            state.tasks.inVault().map { it.id.value }
        )
    }

    @Test
    fun cleanSweepShowsOnceADay() {
        val main = task("a", Tier.MAIN)
        val both = state(main, main.copy(id = TaskId("b"), rank = Rank("a")), task("side"))
        assertFalse(both.shownBy(Command.Complete(a)).any { it is CelebrateCleanSweep })

        val oneLeft = both.run(Command.Complete(TaskId("b")))
        assertTrue(CelebrateCleanSweep(mainCount = 2) in oneLeft.shownBy(Command.Complete(a)))

        val again = oneLeft.run(Command.Complete(a)).run(Command.Reopen(a))
        assertFalse(again.shownBy(Command.Complete(a)).any { it is CelebrateCleanSweep })
    }

    @Test
    fun whatAnEarlierDayLeftKeepsTheDayFromBeingSwept() {
        val state = state(task("old", Tier.MAIN, day(-1)), task("a", Tier.MAIN))
            .copy(settings = Settings(autoRollover = false))

        val effects = decide(state, Command.Complete(a), context())
        assertFalse(effects.any { it is CelebrateCleanSweep })
        val oneLeft = state.after(effects)
        assertEquals(DayRecord(TODAY, 2, 1), oneLeft.dayRecord(TODAY, context().now))
        assertEquals(listOf(DayRecord(TODAY, 2, 1)), oneLeft.run(Command.OpenApp, 1).records)

        val shown = oneLeft.shownBy(Command.Complete(TaskId("old")))
        assertTrue(CelebrateCleanSweep(mainCount = 1) in shown)
    }

    @Test
    fun aFlightWestKeepsTheCleanSweep() {
        val newYork = TimeZone.of("America/New_York")
        val swept = state(task("a", Tier.MAIN)).run(Command.Complete(a))

        val landed = Now(context().now.instant + 12.hours, newYork, LocalTime(4, 0))

        assertEquals(TODAY, landed.today)
        assertEquals(DayRecord(TODAY, 1, 1), swept.dayRecord(TODAY, landed))
    }

    @Test
    fun aTaskDoneAheadDoesNotSweepItsDay() {
        val ahead = state(task("a", Tier.MAIN, day(1))).run(Command.Complete(a))
            .run(Command.OpenApp, 1)
        assertEquals(DayRecord(day(1), 0, 0), ahead.dayRecord(day(1), context(1).now))
        assertEquals(emptyList(), ahead.run(Command.OpenApp, 2).records)

        val onItsDay = state(task("a", Tier.MAIN, day(1))).run(Command.OpenApp, 1)
            .run(Command.Complete(a), 1)
        assertEquals(DayRecord(day(1), 1, 1), onItsDay.dayRecord(day(1), context(1).now))
    }

    @Test
    fun aSideQuestDoesNotSweep() {
        val shown = state(task("a")).shownBy(Command.Complete(a))

        assertFalse(shown.any { it is CelebrateCleanSweep })
    }

    @Test
    fun aRepeatingTaskLeavesTheNextOne() {
        val mondays = task("a", planned = day(-3))
            .copy(repeatRule = RepeatRule(setOf(DayOfWeek.MONDAY)))
        val done = state(mondays).run(Command.Complete(a))

        val next = done.task("a~2")
        assertEquals(day(4), next.plannedDate)
        assertEquals(TaskStatus.Open, next.status)
        assertEquals(a, next.repeatOf)

        val reopened = done.run(Command.Reopen(a))
        assertEquals(listOf("a"), reopened.tasks.map { it.id.value })
        assertEquals(TODAY, reopened.task("a").plannedDate)
        assertEquals(TaskStatus.Open, reopened.task("a").status)
    }

    private val eachWayOut: List<(Occurrences?) -> Command.Leaving> = listOf(
        { Command.SendToVault(a, it) },
        { Command.SendAllToVault(listOf(a), it) },
        { Command.LetGo(a, it) },
        { Command.Delete(a, it) }
    )

    @Test
    fun aRepeatingTaskLeavesOnlyAfterAnAnswer() {
        val repeating = state(task("a").copy(repeatRule = daily))
        for (command in eachWayOut.map { it(null) }) {
            assertEquals(
                listOf<Effect>(AskWhichOnes(listOf(a))),
                decide(repeating, command, context()),
                "$command"
            )
            val once = state(task("a"))
            assertEquals(emptyList(), once.shownBy(command), "$command")
            assertFalse(once == once.run(command), "$command")
        }
    }

    @Test
    fun onlyThisOneLeavesTheNextOneAsTheRepeatSays() {
        val mondays = task("a", Tier.MAIN, day(-3)).copy(
            repeatRule = RepeatRule(setOf(DayOfWeek.MONDAY)),
            dueDate = TODAY,
            overdue = true,
            untouchedDays = 2
        )
        val before = state(mondays).run(Command.AddItem(a, "step"))
            .run(Command.TickItem(ChecklistItemId("new-0-1"), done = true))
        for (command in eachWayOut.map { it(Occurrences.ONLY_THIS) }) {
            val after = before.run(command)

            val next = after.tasks.single { it.repeatRule != null }
            assertEquals(day(4), next.plannedDate, "$command")
            assertEquals(Tier.MAIN, next.tier, "$command")
            assertNull(next.dueDate, "$command")
            assertFalse(next.overdue, "$command")
            assertFalse(after.checklist.of(next.id).single().done, "$command")
        }
    }

    @Test
    fun allOfThemEndsTheSeries() {
        val before = state(task("a").copy(repeatRule = daily))
        for (command in eachWayOut.map { it(Occurrences.ALL) }) {
            val open = before.run(command).tasks.filter { it.status == TaskStatus.Open }

            assertTrue(open.all { it.repeatRule == null && it.plannedDate == null }, "$command")
        }
    }

    @Test
    fun theOneForTheVaultKeepsWhatWasDoneOnItAndDoesNotRepeat() {
        val before = state(task("a").copy(repeatRule = daily, notes = "Bring the form"))
            .run(Command.AddItem(a, "step"))
            .run(Command.TickItem(ChecklistItemId("new-0-1"), done = true))

        val after = before.run(Command.SendToVault(a, Occurrences.ONLY_THIS))

        val waiting = after.tasks.inVault().single()
        assertEquals("Bring the form", waiting.notes)
        assertNull(waiting.repeatRule)
        assertTrue(after.checklist.of(waiting.id).single().done)
    }

    @Test
    fun aRepeatAmongManyForTheVaultLeavesTheOthersAlone() {
        val ids = listOf(TaskId("b"), a)
        val before = state(task("a").copy(repeatRule = daily), task("b"))
        assertEquals(
            listOf<Effect>(AskWhichOnes(listOf(a))),
            before.shownBy(Command.SendAllToVault(ids))
        )

        val once = before.run(Command.SendAllToVault(ids, Occurrences.ONLY_THIS))
        assertEquals(2, once.tasks.inVault().size)
        assertEquals(day(1), once.task("a").plannedDate)

        val all = before.run(Command.SendAllToVault(ids, Occurrences.ALL))
        assertEquals(listOf("b", "a"), all.tasks.inVault().map { it.id.value })
    }

    @Test
    fun aFinishedRepeatIsDeletedAloneOrWithTheNextOne() {
        val done = state(task("a").copy(repeatRule = daily)).run(Command.Complete(a))
        assertEquals(listOf<Effect>(AskWhichOnes(listOf(a))), done.shownBy(Command.Delete(a)))

        val alone = done.run(Command.Delete(a, Occurrences.ONLY_THIS))
        assertEquals(listOf("a~2"), alone.tasks.map { it.id.value })
        assertEquals(emptyList(), done.run(Command.Delete(a, Occurrences.ALL)).tasks)

        val over = done.run(Command.LetGo(TaskId("a~2"), Occurrences.ALL))
        assertEquals(emptyList(), over.shownBy(Command.Delete(a)))
    }

    @Test
    fun aNextRepeatThatTheUserWorkedOnStays() {
        val next = TaskId("a~2")
        val done = state(task("a").copy(repeatRule = daily)).run(Command.Complete(a))
        val worked = listOf(
            Command.Edit(next) { it.copy(notes = "Bring the form") },
            Command.AddItem(next, "Step"),
            Command.Move(next, Tier.MAIN, null)
        )
        for (command in worked) {
            val reopened = done.run(command).run(Command.Reopen(a))
            assertEquals(daily, reopened.task("a~2").repeatRule, "$command")
            assertNull(reopened.task("a").repeatRule, "$command")
        }
    }

    @Test
    fun twoDevicesThatFinishOneTaskMakeTheSameNextOne() {
        val before = state(task("a").copy(repeatRule = daily)).run(Command.AddItem(a, "step"))

        val (one, other) = List(2) { device ->
            before.after(
                decide(
                    before,
                    Command.Complete(a),
                    RuleContext(context().now) {
                        "$device"
                    }
                )
            )
        }

        assertEquals(one, other)
        assertEquals(1, one.checklist.count { it.taskId == TaskId("a~2") })
    }

    @Test
    fun aSeriesThatStartsAgainKeepsWhatWasDone() {
        val moved = state(task("a").copy(repeatRule = daily)).run(Command.Complete(a))
            .run(Command.Complete(TaskId("a~2")), 1)
            .run(Command.Reopen(a), 1)
            .run(Command.Edit(a) { it.copy(repeatRule = daily) }, 1)

        val again = moved.run(Command.Complete(a), 2)

        assertTrue(again.task("a~2").status is TaskStatus.Done)
        assertEquals(4, again.tasks.size)
    }

    @Test
    fun theNextRepeatIsNeverInThePast() {
        val old = task("a", planned = day(-10))
            .copy(repeatRule = RepeatRule(setOf(DayOfWeek.MONDAY)))

        assertEquals(day(4), state(old).run(Command.Complete(a)).task("a~2").plannedDate)
    }

    @Test
    fun reopeningAnOldRepeatDoesNotStartASecondSeries() {
        val repeating = task("a").copy(repeatRule = daily)
        val twoDone = state(repeating).run(Command.Complete(a))
            .run(Command.Complete(TaskId("a~2")), 1)

        val reopened = twoDone.run(Command.Reopen(a), 1)

        assertEquals(TaskStatus.Open, reopened.task("a").status)
        val series = reopened.tasks.filter {
            it.status == TaskStatus.Open && it.repeatRule != null
        }
        assertEquals(listOf("a~3"), series.map { it.id.value })
    }

    @Test
    fun deletingAFinishedRepeatDoesNotCutTheSeries() {
        val repeating = task("a").copy(repeatRule = daily)
        val twoDone = state(repeating).run(Command.Complete(a))
            .run(Command.Complete(TaskId("a~2")), 1)

        val state = twoDone.run(
            Command.Delete(TaskId("a~2"), Occurrences.ONLY_THIS),
            1
        ).run(Command.Reopen(a), 1)

        assertEquals(1, state.tasks.count { it.status == TaskStatus.Open })
    }

    @Test
    fun aDragChangesTierAndPlace() {
        val state = state(
            task("a").copy(rank = Rank("a")),
            task("b", Tier.MAIN).copy(rank = Rank("a")),
            task("c", Tier.MAIN).copy(rank = Rank("b"))
        )
        val table = mapOf(
            null to listOf("a", "b", "c"),
            "b" to listOf("b", "a", "c"),
            "c" to listOf("b", "c", "a")
        )
        for ((below, expected) in table) {
            val moved = state.run(Command.Move(a, Tier.MAIN, below?.let(::TaskId)))
            assertEquals(expected, moved.ids(Tier.MAIN, TODAY), "below $below")
        }
    }

    @Test
    fun belowATaskOfAnEarlierDayIsTheTopOfToday() {
        val left = task("left", planned = day(-1)).copy(rank = Rank("z"))
        val state = state(left, task("a").copy(rank = Rank("m")), task("b").copy(rank = Rank("p")))

        val moved = state.run(Command.Move(TaskId("b"), Tier.SIDE, TaskId("left")))

        assertEquals(listOf("b", "a"), moved.ids(Tier.SIDE, TODAY))
    }

    @Test
    fun aDragBetweenEqualRanksStillWorks() {
        // Two phones can give two tasks the same rank before they sync.
        val state = state(task("a").copy(rank = Rank("z")), task("c"), task("d"), task("b"))
        assertEquals(listOf("b", "c", "d", "a"), state.ids(Tier.SIDE, TODAY))

        val moved = state.run(Command.Move(a, Tier.SIDE, TaskId("b")))

        assertEquals(listOf("b", "a", "c", "d"), moved.ids(Tier.SIDE, TODAY))
    }

    @Test
    fun bonusFreezesTheCountUntilTheTaskLeavesIt() {
        val twice = state(task("a", Tier.MAIN).copy(pushCount = 2, overdue = true))

        val inBonus = twice.run(Command.Move(a, Tier.BONUS, null))
        assertEquals(2, inBonus.task("a").pushCount)
        assertFalse(inBonus.task("a").overdue)

        assertEquals(0, inBonus.run(Command.Move(a, Tier.SIDE, null)).task("a").pushCount)
        assertEquals(2, twice.run(Command.Move(a, Tier.SIDE, null)).task("a").pushCount)
    }

    @Test
    fun anEditCountsAsTouchingABonusTask() {
        val state = state(task("a", Tier.BONUS).copy(untouchedDays = 2, notes = "old"))
            .run(Command.Edit(a) { TaskDetails("New title") })

        assertEquals("New title", state.task("a").title)
        assertNull(state.task("a").notes)
        assertEquals(0, state.task("a").untouchedDays)
    }

    @Test
    fun aTaskThatStartsToRepeatLosesItsCount() {
        val twice = finalBoss.copy(pushCount = 2, needsDecision = false, untouchedDays = 1)
        val state = state(twice).run(Command.Edit(a) { it.copy(repeatRule = daily) })

        assertEquals(
            twice.copy(pushCount = 0, overdue = false, untouchedDays = 0, repeatRule = daily),
            state.task("a")
        )
    }

    @Test
    fun aRepeatIsNoWayAroundFinalBoss() {
        val edit = Command.Edit(a) { it.copy(title = "New title", repeatRule = daily) }

        assertEquals(listOf<Effect>(AskFinalBoss(a)), state(finalBoss).shownBy(edit))
        assertEquals(finalBoss.copy(title = "New title"), state(finalBoss).run(edit).task("a"))
    }

    @Test
    fun anEditStartsFromWhatTheTaskIs() {
        val before = task("a").copy(notes = "old", estimateMin = 30, dueDate = day(3))
        val state = state(before).run(Command.Edit(a) { it.copy(title = "New title") })

        assertEquals(before.copy(title = "New title"), state.task("a"))
    }

    @Test
    fun anAreaCanBeSetAndGoesAlongWithACopy() {
        val tagged = state(task("a")).run(Command.Edit(a) { it.copy(area = Area.WORK) })
        assertEquals(Area.WORK, tagged.task("a").area)

        val copied = tagged.run(Command.Duplicate(a))
        assertEquals(listOf<Area?>(Area.WORK, Area.WORK), copied.tasks.map { it.area })
    }

    @Test
    fun charactersThatABackupRefusesAreLeftOut() {
        val typed = TaskDetails("Call\u0000 mum", notes = "Ring\u0007 twice\n")
        val expected = TaskDetails("Call mum", notes = "Ring twice\n")

        val added = state().run(Command.Add(NewTask(typed, TODAY))).tasks.single()
        assertEquals(expected, added.details)
        assertEquals(expected, state(task("a")).run(Command.Edit(a) { typed }).task("a").details)
    }

    @Test
    fun aDuplicateStartsFresh() {
        val state = state(finalBoss.copy(notes = "n")).run(Command.Duplicate(a))

        val copy = state.task("new-0-1")
        assertEquals("Title of a" to "n", copy.title to copy.notes)
        assertEquals(0, copy.pushCount)
        assertEquals(listOf("a", "new-0-1"), state.ids(Tier.MAIN, TODAY))
        assertEquals(day(1), state.run(Command.Duplicate(a), 1).task("new-1-1").plannedDate)
    }

    @Test
    fun aDecisionLeavesNothingOfTheOldCount() {
        val old = finalBoss.copy(untouchedDays = 2)

        val picked = state(old).run(Command.PickDate(a, day(3))).task("a")
        assertEquals(task("a", Tier.MAIN, day(3)), picked.copy(rank = old.rank))

        val vault = state(old).run(Command.SendToVault(a)).task("a")
        assertEquals(task("a", planned = null), vault.copy(rank = old.rank))

        val moved = state(old.copy(needsDecision = false)).run(Command.Move(a, Tier.SIDE, null))
        assertEquals(task("a").copy(pushCount = 3), moved.task("a").copy(rank = old.rank))
    }

    @Test
    fun aRitualIsFinishedOnce() {
        val command = Command.FinishRitual(Ritual.LOCK_IN, seconds = 20)
        val finished = state().run(command)

        assertEquals(TODAY, finished.day.lastLockInDate)
        assertEquals(emptyList(), decide(finished, command, context()))
    }

    @Test
    fun catchUpCanSendEverythingToTheVault() {
        val ids = listOf(a, TaskId("b"), TaskId("gone"))
        val state = state(finalBoss, task("b")).run(Command.SendAllToVault(ids))

        assertEquals(listOf(null, null), state.tasks.map { it.plannedDate })
        assertEquals(listOf(0, 0), state.tasks.map { it.pushCount })
    }

    @Test
    fun aLateTapOnAClosedOrMissingTaskDoesNothing() {
        val dropped = TaskStatus.Dropped(context().now.instant)
        val commands = listOf(
            Command.Complete(a),
            Command.Push(a),
            Command.SendToVault(a),
            Command.LetGo(a),
            Command.Reopen(a)
        )
        for (command in commands) {
            assertEquals(emptyList(), decide(state(), command, context()), "$command, gone")
            val closed = state(task("a").copy(status = dropped))
            assertEquals(emptyList(), decide(closed, command, context()), "$command, dropped")
        }
    }

    @Test
    fun deleteRemovesTheTask() {
        assertEquals(emptyList(), state(task("a")).run(Command.Delete(a)).tasks)
    }

    @Test
    fun finishingAnOldTaskDoesNotRewriteItsDay() {
        val missed = state(task("a", Tier.MAIN)).copy(settings = Settings(autoRollover = false))
            .run(Command.OpenApp, 1)

        val finishedLate = missed.run(Command.Complete(a), 1).run(Command.StartDay, 2)

        assertEquals(listOf(DayRecord(TODAY, mainTotal = 1, mainDone = 0)), finishedLate.records)
    }

    @Test
    fun moveAllToTodayTakesOnlyWhatIsLeftBehind() {
        val state = state(task("a"), task("b").copy(plannedDate = day(3)))
            .run(Command.MoveAllToToday(listOf(a, TaskId("b"), TaskId("gone"))), 2)

        assertEquals(day(2), state.task("a").plannedDate)
        assertEquals(0, state.task("a").pushCount)
        assertEquals(day(3), state.task("b").plannedDate)
    }

    @Test
    fun aTapOnANotificationCountsAsBeingHere() {
        // The app stays closed on the second day, and the user only pushes a reminder.
        val state = state(task("a"), task("b")).run(Command.StartDay, 1)
            .run(Command.Push(a, confirmed = true), 1)
        assertEquals(day(1), state.day.lastActiveDate)

        assertEquals(day(2), state.run(Command.StartDay, 2).task("b").plannedDate)
    }

    @Test
    fun aTapBeforeTheDayIsOpenKeepsTheGap() {
        val state = state(task("a"), task("b")).run(Command.Push(a), 3)

        assertEquals(TODAY, state.day.lastActiveDate)
        assertTrue(decide(state, Command.OpenApp, context(3)).any { it is ShowCatchUp })
    }

    @Test
    fun theDayCommandsReachTheRollover() {
        val state = state(task("a"))

        assertEquals(day(1), state.run(Command.StartDay, 1).task("a").plannedDate)
        assertEquals(TODAY, state.run(Command.StartDay, 2).task("a").plannedDate)
        assertEquals(day(2), state.run(Command.OpenApp, 2).task("a").plannedDate)
    }
}

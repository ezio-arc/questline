package io.github.ezio4518.questline.core.data

import androidx.room3.Room
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.DayRecord
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.ShowCatchUp
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.sync.Account
import io.github.ezio4518.questline.core.sync.Backend
import io.github.ezio4518.questline.core.sync.RowKey
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.Supabase
import io.github.ezio4518.questline.core.sync.SyncEngine
import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.User
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.FakeStopSource
import io.github.ezio4518.questline.core.testing.FakeSyncServer
import io.github.ezio4518.questline.core.testing.InMemorySessionStore
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.RecordingLogger
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject

private val TODAY = LocalDate(2026, 12, 25)
private val MORNING = Instant.parse("2026-12-25T08:00:00Z")
private val LOGIN = Session("me", "a@b.c", "access", "refresh", MORNING + 900.days)

class BackupTest {
    private val server = FakeSyncServer()
    private val databases = mutableListOf<QuestlineDatabase>()

    private inner class Phone(scope: CoroutineScope, session: Session? = LOGIN) {
        val clock = FakeClock(MORNING)
        val time = TestTimeSource()
        val settings = InMemorySettingsRepository(AppSettings(shareUsage = true))
        val sessions = InMemorySessionStore(session)
        private val database =
            Room.inMemoryDatabaseBuilder<QuestlineDatabase>().open().also { databases += it }
        val storage = Storage(database, settings, clock)
        val quests = testQuests(storage.tasks, scope, clock, settings = settings)
        private val account = Account(Supabase(Backend("https://quest.test", "")), sessions, clock)
        private val engine = SyncEngine({ server }, storage.sync, RecordingLogger())
        val source = FakeStopSource()
        private val stops = RemoteStops(settings, source)
        val backup = Backup(account, engine, quests, scope, stops, clock, time)
        val changes = OwnChanges(
            storage.tasks,
            settings,
            storage.inbox,
            storage.sync,
            backup,
            RecordingLogger(),
            pause = 100.milliseconds
        )

        suspend fun add(title: String, tier: Tier = Tier.SIDE): TaskId {
            quests.send(Command.Add(NewTask(TaskDetails(title), TODAY, tier)))
            return tasks().first { it.title == title }.id
        }

        suspend fun tasks() = storage.tasks.state.first().tasks

        suspend fun state() = backup.state.first()
    }

    @AfterTest
    fun close() = databases.forEach { it.close() }

    @Test
    fun withoutALoginNothingIsSent() = runTest {
        val phone = Phone(backgroundScope, session = null)
        phone.add("Visa")

        assertNull(phone.backup.sync())
        assertEquals(BackupState(), phone.state())
        assertEquals(emptyMap(), server.rows)
    }

    @Test
    fun aSyncIsRememberedWithItsTimeAndItsProblem() = runTest {
        val phone = Phone(backgroundScope)
        phone.add("Visa")
        assertEquals(BackupState(User("me", "a@b.c")), phone.state())

        phone.backup.sync()
        assertEquals(BackupState(User("me", "a@b.c"), syncedAt = MORNING), phone.state())

        server.problem = SyncProblem.OFFLINE
        phone.clock.instant += 1.days
        phone.backup.sync()
        val offline = phone.state()
        assertEquals(MORNING, offline.syncedAt)
        assertEquals(SyncProblem.OFFLINE, offline.problem)

        server.problem = null
        phone.backup.sync()
        assertNull(phone.state().problem)
    }

    @Test
    fun catchingUpPullsOnlyWhenAnotherDeviceChangedSomething() = runTest {
        val (mac, phone) = Phone(backgroundScope) to Phone(backgroundScope)
        phone.backup.sync()
        mac.backup.sync()
        val before = server.pulls

        phone.backup.catchUp()
        assertEquals(before, server.pulls)

        mac.add("Visa")
        mac.backup.sync()
        phone.backup.catchUp()
        assertEquals(listOf("Visa"), phone.tasks().map { it.title })
    }

    @Test
    fun catchingUpAfterTheNetworkCameBackSendsWhatWaited() = runTest {
        val phone = Phone(backgroundScope)
        phone.backup.sync()
        server.problem = SyncProblem.OFFLINE
        phone.add("Visa")
        phone.backup.sync()
        phone.backup.catchUp()
        assertEquals(SyncProblem.OFFLINE, phone.state().problem)

        server.problem = null
        phone.backup.catchUp()

        assertNull(phone.state().problem)
        assertEquals(1, server.rows.keys.count { it.kind == TASK })
    }

    @Test
    fun catchingUpDoesNothingWithoutALoginOrWhileTheSyncIsStopped() = runTest {
        val signedOut = Phone(backgroundScope, session = null)
        val stopped = Phone(backgroundScope)
        server.put(RowKey(TASK, "unknown"), JsonObject(emptyMap()))
        stopped.source.stopped.value = setOf(Stoppable.SYNC)

        signedOut.backup.catchUp()
        stopped.backup.catchUp()

        assertEquals(0, server.looks)
        assertEquals(0, server.pulls)
    }

    /** As when the user opens and closes the app again and again. */
    private suspend fun Phone.looksIn(time: Duration): Int {
        val before = server.looks
        this.time += time
        repeat(3) { backup.catchUp() }
        return server.looks - before
    }

    @Test
    fun aBusyServerIsAskedLessAndLess() = runTest {
        val phone = Phone(backgroundScope)
        phone.backup.sync()
        server.problem = SyncProblem.OTHER

        assertEquals(1, phone.looksIn(0.seconds))
        assertEquals(0, phone.looksIn(29.seconds))
        assertEquals(1, phone.looksIn(1.seconds))
        assertEquals(0, phone.looksIn(59.seconds))
        assertEquals(1, phone.looksIn(1.seconds))
        assertNull(phone.state().problem)

        server.problem = null
        assertEquals(0, phone.looksIn(1.minutes))
        assertEquals(3, phone.looksIn(1.minutes))
    }

    @Test
    fun theNetworkCanComeBackAtAnyMoment() = runTest {
        val phone = Phone(backgroundScope)
        server.problem = SyncProblem.OFFLINE
        phone.backup.sync()
        assertEquals(3, phone.looksIn(0.seconds))
    }

    @Test
    fun anAppThatIsTooOldFailsOnceInFiveMinutes() = runTest {
        val phone = Phone(backgroundScope)
        server.put(RowKey(TASK, "unknown"), JsonObject(emptyMap()))
        phone.backup.catchUp()
        assertEquals(SyncProblem.APP_TOO_OLD, phone.state().problem)

        val before = server.pulls
        phone.looksIn(4.minutes)
        assertEquals(before, server.pulls)
        phone.looksIn(1.minutes)
        assertEquals(before + 1, server.pulls)
    }

    @Test
    fun aSolvedProblemEndsTheRestAndWhatWaitedGoesOut() = runTest {
        val (mac, phone) = Phone(backgroundScope) to Phone(backgroundScope)
        phone.backup.sync()
        server.problem = SyncProblem.OTHER
        phone.add("Visa")
        phone.backup.sync()
        assertEquals(0, phone.looksIn(1.seconds))

        server.problem = null
        phone.time += 30.seconds
        phone.backup.catchUp()
        assertNull(phone.state().problem)
        assertEquals(1, server.rows.keys.count { it.kind == TASK })

        server.problem = SyncProblem.OTHER
        phone.backup.sync()
        server.problem = null
        phone.backup.sync()
        mac.add("Gym")
        mac.backup.sync()
        phone.backup.catchUp()
        assertEquals(setOf("Visa", "Gym"), phone.tasks().map { it.title }.toSet())
    }

    @Test
    fun aLookWithoutAnAnswerHoldsUpNoSync() = runTest {
        val phone = Phone(backgroundScope)
        phone.add("Visa")
        val isAsked = CompletableDeferred<Unit>()
        server.beforeLook = {
            server.beforeLook = {}
            isAsked.complete(Unit)
            awaitCancellation()
        }
        backgroundScope.launch { phone.backup.catchUp() }
        isAsked.await()

        assertTrue(phone.backup.sync() is SyncOutcome.Done)
    }

    @Test
    fun followingLooksAgainAndAgain() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val phone = Phone(scope)
        val looks = Channel<Unit>(Channel.UNLIMITED)
        server.beforeLook = { looks.send(Unit) }

        val follow = scope.launch { phone.backup.follow(10.milliseconds) }
        withTimeout(LONG_ENOUGH) { repeat(3) { looks.receive() } }

        follow.cancel()
        scope.coroutineContext[Job]!!.cancel()
    }

    @Test
    fun aStoppedSyncSendsNothingAndGoesOnAfterwards() = runTest {
        val phone = Phone(backgroundScope)
        phone.add("Visa")
        phone.source.stopped.value = setOf(Stoppable.SYNC)

        phone.backup.sync()
        assertEquals(SyncProblem.PAUSED, phone.state().problem)
        assertEquals(emptyMap(), server.rows)

        phone.source.stopped.value = emptySet()
        phone.backup.sync()
        assertNull(phone.state().problem)
        assertEquals(MORNING, phone.state().syncedAt)
    }

    @Test
    fun aLoginThatIsOverSaysSo() = runTest {
        val phone = Phone(backgroundScope, LOGIN.copy(isOver = true))

        assertEquals(SyncProblem.SIGNED_OUT, phone.state().problem)
        assertEquals(false, phone.backup.isOn.first())
    }

    @Test
    fun aTaskFromYesterdayThatComesInIsOnToday() = runTest {
        val (old, new) = Phone(backgroundScope) to Phone(backgroundScope)
        val id = old.add("Visa")
        old.backup.sync()
        new.clock.instant += 1.days
        new.quests.send(Command.OpenApp)

        new.backup.sync()

        val task = new.tasks().single { it.id == id }
        assertEquals(TODAY + DatePeriod(days = 1), task.plannedDate)
    }

    @Test
    fun aTaskFromYesterdayIsOnTodayAlsoWhenThePushFails() = runTest {
        val (old, new) = Phone(backgroundScope) to Phone(backgroundScope)
        val id = old.add("Visa")
        old.backup.sync()
        new.add("Gym")
        new.clock.instant += 1.days
        new.quests.send(Command.OpenApp)
        server.losesNextAnswer = true

        val outcome = assertIs<SyncOutcome.Failed>(new.backup.sync())

        assertTrue(outcome.received > 0)
        assertEquals(TODAY + DatePeriod(days = 1), new.tasks().single { it.id == id }.plannedDate)
    }

    @Test
    fun aNewLoginStartsWithoutTheOldProblem() {
        val refused = SyncProgress(problem = SyncProblem.SIGNED_OUT, userId = LOGIN.userId)
        assertNull(refused.problemOf(LOGIN))
        assertEquals(SyncProblem.SIGNED_OUT, refused.problemOf(LOGIN.copy(isOver = true)))

        val failed = refused.copy(problem = SyncProblem.OTHER)
        assertEquals(SyncProblem.OTHER, failed.problemOf(LOGIN))
        assertNull(failed.problemOf(LOGIN.copy(userId = "somebody else")))
    }

    @Test
    fun aStopIsAskedForBeforeTheSyncAndShownAtOnce() = runTest {
        val phone = Phone(backgroundScope)
        phone.add("Visa")
        phone.source.onRefresh = { phone.source.stopped.value = setOf(Stoppable.SYNC) }

        phone.backup.sync()
        assertEquals(emptyMap(), server.rows)
        assertEquals(SyncProblem.PAUSED, phone.state().problem)

        phone.source.stopped.value = emptySet()
        assertNull(phone.state().problem)
    }

    @Test
    fun aSyncDoesNotWaitForASourceOfStopsThatNeverAnswers() = runTest {
        val phone = Phone(backgroundScope)
        phone.add("Visa")
        val answer = CompletableDeferred<Unit>()
        phone.source.onRefresh = {
            answer.await()
            phone.source.stopped.value = setOf(Stoppable.SYNC)
        }

        assertTrue(phone.backup.sync() is SyncOutcome.Done)
        assertEquals(1, server.rows.keys.count { it.kind == TASK })

        answer.complete(Unit)
        assertEquals(SyncOutcome.Failed(SyncProblem.PAUSED), phone.backup.sync())
    }

    @Test
    fun theDayWaitsForTheServerButNotForLong() = runTest {
        val phone = Phone(backgroundScope)
        phone.add("Visa")
        val answer = CompletableDeferred<Unit>()
        server.beforeNextPush = { answer.await() }

        phone.backup.syncBeforeTheDay()
        assertTrue(phone.state().isRunning)
        assertEquals(emptyMap(), server.rows)

        answer.complete(Unit)
        assertTrue(phone.backup.sync() is SyncOutcome.Done)
        assertEquals(1, server.rows.keys.count { it.kind == TASK })
        assertEquals(false, phone.state().isRunning)
    }

    @Test
    fun aNewPhoneGoesOnWhereTheOldOneStopped() = runTest {
        val (old, new) = Phone(backgroundScope) to Phone(backgroundScope)
        old.quests.send(Command.OpenApp)
        old.quests.send(Command.Complete(old.add("Visa", Tier.MAIN)))
        old.add("Gym")
        old.backup.sync()
        new.clock.instant += 3.days
        new.quests.send(Command.OpenApp)

        new.backup.sync()
        val opened = assertIs<CommandResult.Saved>(new.quests.send(Command.OpenApp))

        assertEquals(1, opened.decision.effects.count { it is ShowCatchUp })
        val state = new.storage.tasks.state.first()
        assertEquals(TODAY + DatePeriod(days = 3), state.day.lastRolloverDate)
        assertEquals(listOf(DayRecord(TODAY, mainTotal = 1, mainDone = 1)), state.records)
        assertEquals(
            TODAY + DatePeriod(days = 3),
            new.tasks().single {
                it.title == "Gym"
            }.plannedDate
        )
    }

    @Test
    fun anErasedPhoneIsEmptyAndTheBackupIsNot() = runTest {
        val phone = Phone(backgroundScope)
        val id = phone.add("Visa")
        phone.quests.send(Command.AddItem(id, "Photos"))
        phone.quests.send(Command.Push(id, confirmed = true))
        phone.quests.send(Command.OpenApp)
        phone.backup.sync()
        val saved = server.rows

        assertTrue(phone.storage.erase())

        assertEquals(emptyList(), phone.tasks())
        assertEquals(saved, server.rows)
        phone.quests.send(Command.OpenApp)
        phone.backup.sync()
        assertEquals("Visa", phone.tasks().single().title)
        assertEquals(1, phone.quests.pushHistory(id).first().size)
        assertEquals(saved.keys, server.rows.keys)
    }

    @Test
    fun aTaskThatIsNotOnTheServerYetIsNeverErased() = runTest {
        val phone = Phone(backgroundScope)
        phone.add("Visa")
        phone.backup.sync()
        phone.add("From the panel")

        assertFalse(phone.storage.erase())
        assertEquals(setOf("Visa", "From the panel"), phone.tasks().map { it.title }.toSet())

        phone.backup.sync()
        assertTrue(phone.storage.erase())
        assertEquals(emptyList(), phone.tasks())
    }

    @Test
    fun theUserCanEraseWhatIsOnlyHere() = runTest {
        val phone = Phone(backgroundScope)
        val visa = phone.add("Visa")
        phone.add("Gym")
        phone.backup.sync()
        assertEquals(0, phone.storage.tasksNotBackedUp())

        phone.quests.send(Command.AddItem(visa, "Photos"))
        phone.quests.send(Command.Edit(visa) { it.copy(notes = "Bring photos") })
        phone.add("From the panel")
        assertEquals(2, phone.storage.tasksNotBackedUp())

        assertTrue(phone.storage.erase(evenIfOnlyHere = true))
        assertEquals(emptyList(), phone.tasks())
    }

    // The database works on real threads, which the virtual time of runTest doesn't wait for.
    @Test
    fun onlyOwnChangesAskForASync() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val (mine, other) = Phone(scope) to Phone(scope)
        mine.backup.sync()
        var asked = CompletableDeferred<Unit>()
        val follow = scope.launch { mine.changes.follow { asked.complete(Unit) } }

        other.add("From the other phone")
        other.backup.sync()
        mine.backup.sync()
        assertNull(withTimeoutOrNull(1.seconds) { asked.await() })

        mine.add("Visa")
        withTimeout(LONG_ENOUGH) { asked.await() }
        mine.backup.sync()

        asked = CompletableDeferred()
        mine.settings.update { it.copy(theme = ThemeMode.LIGHT) }
        withTimeout(LONG_ENOUGH) { asked.await() }
        follow.cancel()
        scope.coroutineContext[Job]!!.cancel()
    }

    @Test
    fun whatIsLeftFromTheLastStartIsNoNewChange() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val phone = Phone(scope)
        phone.add("Visa")
        val found = Channel<Boolean>(Channel.UNLIMITED)
        val follow = scope.launch { phone.changes.follow(found::send) }
        assertEquals(false, withTimeout(LONG_ENOUGH) { found.receive() })

        phone.add("Gym")
        assertEquals(true, withTimeout(LONG_ENOUGH) { found.receive() })
        follow.cancel()
        scope.coroutineContext[Job]!!.cancel()
    }

    private companion object {
        /** For a busy computer. Nothing waits for its end when all is well. */
        val LONG_ENOUGH = 30.seconds
    }
}

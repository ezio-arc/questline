package io.github.ezio4518.questline.feature.settings

import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.DeviceEraser
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.sync.Account
import io.github.ezio4518.questline.core.sync.Backend
import io.github.ezio4518.questline.core.sync.GoogleProof
import io.github.ezio4518.questline.core.sync.Head
import io.github.ezio4518.questline.core.sync.Pull
import io.github.ezio4518.questline.core.sync.RowKey
import io.github.ezio4518.questline.core.sync.Supabase
import io.github.ezio4518.questline.core.sync.SyncEngine
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.SyncRow
import io.github.ezio4518.questline.core.sync.SyncStore
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.FakeStopSource
import io.github.ezio4518.questline.core.testing.FakeSyncServer
import io.github.ezio4518.questline.core.testing.InMemorySessionStore
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.RecordingLogger
import io.github.ezio4518.questline.core.testing.testQuests
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonObject

private const val LOGIN =
    """{"access_token":"a","refresh_token":"r","expires_in":3600,"user":{"id":"me","email":"a@b.c"}}"""

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private object NoRows : SyncStore {
        override suspend fun begin(userId: String) = Head(0)

        override suspend fun head(userId: String) = Head(0)

        override suspend fun counts(count: String) = Unit

        override suspend fun apply(pull: Pull) = Unit

        override suspend fun changes(): List<SyncRow> = emptyList()

        override suspend fun pushed(rows: List<SyncRow>, revision: Long) = Unit

        override suspend fun forgetServer() = Unit
    }

    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2026-12-26T08:00:00Z"))
    private val sessions = InMemorySessionStore()
    private val server = FakeSyncServer()
    private val tasks = InMemoryTaskRepository()
    private val logger = RecordingLogger()
    private var isOnline = true
    private var status = HttpStatusCode.OK
    private var login = LOGIN
    private var logout: CompletableDeferred<Unit>? = null

    /** How often a task comes in just before the phone is emptied. */
    private var unsent = 0
    private var erased = 0
    private var disconnected = 0
    private var canDisconnect = true
    private var forgotten = 0

    private val proof = object : GoogleLogin {
        override suspend fun ask() = GoogleAnswer.Proof(GoogleProof.Token("token", "nonce"))

        override suspend fun forget() {
            forgotten++
        }
    }

    private val eraser = DeviceEraser(
        tasksNotBackedUp = { unsent },
        eraseTasks = { evenIfOnlyHere ->
            val isEmptied = unsent == 0 || evenIfOnlyHere
            if (isEmptied) erased++ else unsent--
            isEmptied
        },
        disconnect = {
            disconnected++
            canDisconnect
        }
    )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): AccountViewModel {
        val engine = MockEngine.create {
            dispatcher = main
            addHandler { request ->
                if (!isOnline) throw IOException("no network")
                if (request.url.encodedPath.endsWith("logout")) logout?.await()
                val answer = if (status == HttpStatusCode.OK) login else """{"error_code":"no"}"""
                respond(answer, status)
            }
        }
        val supabase = Supabase(Backend("https://quest.test", "")) { HttpClient(engine) }
        val account = Account(supabase, sessions, clock)
        val quests = testQuests(tasks, backgroundScope, clock)
        val scope: CoroutineScope = backgroundScope
        val sync = SyncEngine({ server }, NoRows, RecordingLogger())
        val stops = RemoteStops(InMemorySettingsRepository(), FakeStopSource())
        val backup = Backup(account, sync, quests, scope, stops, clock)
        val model = AccountViewModel(account, backup, eraser, quests, logger, scope, main)
        backgroundScope.launch { model.state.collect() }
        runCurrent()
        return model
    }

    private fun TestScope.signedIn(): AccountViewModel = viewModel().also {
        it.signIn(proof)
        runCurrent()
    }

    private val AccountViewModel.now get() = assertNotNull(state.value)

    @Test
    fun aSignInIsFollowedByABackup() = runTest(main) {
        val model = viewModel()
        assertNull(model.now.backup.user)

        model.signIn(proof)
        runCurrent()

        assertEquals("a@b.c", model.now.backup.user?.email)
        assertNotNull(model.now.backup.syncedAt)
        assertEquals(false, model.now.isBusy)
        assertNull(tasks.state.value.day.lastActiveDate)
    }

    /** The day that comes with them can be over already. */
    @Test
    fun tasksFromTheServerOpenTheDay() = runTest(main) {
        server.put(RowKey("task", "x"), JsonObject(emptyMap()))
        signedIn()
        assertEquals(LocalDate(2026, 12, 26), tasks.state.value.day.lastActiveDate)
    }

    @Test
    fun everyAnswerOfGoogleHasItsText() = runTest(main) {
        val model = viewModel()
        fun problemAfter(login: GoogleLogin): AccountProblem? {
            model.signIn(login)
            runCurrent()
            return model.now.problem
        }

        assertEquals(AccountProblem.NO_GOOGLE, problemAfter { GoogleAnswer.Unavailable })
        assertEquals(AccountProblem.SIGN_IN_FAILED, problemAfter { GoogleAnswer.Failed })
        assertNull(problemAfter { GoogleAnswer.Cancelled })
        status = HttpStatusCode.BadRequest
        assertEquals(AccountProblem.SIGN_IN_FAILED, problemAfter(proof))
        isOnline = false
        assertEquals(AccountProblem.OFFLINE, problemAfter(proof))
        assertNull(sessions.saved)
        assertEquals(
            listOf("SIGN_IN_REFUSED PROBLEM=SIGNED_OUT STATUS=400"),
            logger.entries.map { it.text }
        )
    }

    @Test
    fun aCancelledSignInStartsNoBackup() = runTest(main) {
        val model = signedIn()
        val pulls = server.pulls
        model.signIn { GoogleAnswer.Cancelled }
        runCurrent()
        assertEquals(pulls, server.pulls)
    }

    @Test
    fun aSecondTapAsksGoogleOnlyOnce() = runTest(main) {
        val model = viewModel()
        val answer = CompletableDeferred<GoogleAnswer>()
        var asked = 0
        val slow = GoogleLogin {
            asked++
            answer.await()
        }

        repeat(3) {
            model.signIn(slow)
            runCurrent()
        }
        assertEquals(AccountWork.SIGN_IN, model.now.work)
        answer.complete(GoogleAnswer.Cancelled)
        runCurrent()

        assertEquals(1, asked)
        assertEquals(false, model.now.isBusy)
    }

    @Test
    fun anotherAccountGetsTheTasksOnlyAfterAYes() = runTest(main) {
        val model = signedIn()
        login = LOGIN.replace("\"me\"", "\"other\"").replace("a@b.c", "x@y.z")

        model.signIn(proof)
        runCurrent()
        assertEquals("x@y.z", model.now.otherUser?.email)
        assertEquals("a@b.c", model.now.backup.user?.email)

        model.answerOtherUser(isWanted = false)
        runCurrent()
        assertNull(model.now.otherUser)
        assertNull(model.now.problem)
        assertEquals("a@b.c", model.now.backup.user?.email)

        model.signIn(proof)
        runCurrent()
        model.answerOtherUser(isWanted = true)
        runCurrent()
        assertEquals("x@y.z", model.now.backup.user?.email)
    }

    @Test
    fun tasksAreRemovedOnlyAfterABackup() = runTest(main) {
        val model = signedIn()

        server.problem = SyncProblem.OFFLINE
        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()
        assertEquals(AccountProblem.NOT_REMOVED, model.now.problem)
        assertEquals(0, erased + disconnected + forgotten)
        assertNotNull(sessions.saved)

        server.problem = null
        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()
        assertEquals(listOf(1, 1, 1), listOf(erased, disconnected, forgotten))
        assertNull(sessions.saved)
    }

    @Test
    fun aTokenThatStaysIsNotKeptFromTheUser() = runTest(main) {
        val model = signedIn()
        canDisconnect = false

        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()

        assertEquals(AccountProblem.TOKENS_STAY, model.now.problem)
        assertNull(sessions.saved)
    }

    @Test
    fun aTaskThatComesInDuringTheBackupGetsOneMoreBackup() = runTest(main) {
        val model = signedIn()
        val pulls = server.pulls
        unsent = 1

        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()

        assertEquals(2, server.pulls - pulls)
        assertEquals(1, erased)
        assertNull(sessions.saved)
    }

    @Test
    fun nothingIsRemovedWhileTasksKeepComingIn() = runTest(main) {
        val model = signedIn()
        unsent = Int.MAX_VALUE

        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()

        assertEquals(0, erased + disconnected)
        assertNotNull(sessions.saved)
        assertEquals(AccountProblem.NOT_REMOVED, model.now.problem)
    }

    @Test
    fun aSignOutGoesOnWithoutTheScreen() = runTest(main) {
        val model = signedIn()
        val answer = CompletableDeferred<Unit>().also { logout = it }

        model.signOut(proof, TasksHere.KEEP)
        runCurrent()
        assertEquals(AccountWork.SIGN_OUT, model.now.work)
        assertEquals(0, forgotten)

        model.viewModelScope.cancel()
        answer.complete(Unit)
        runCurrent()
        assertEquals(1, forgotten)
    }

    @Test
    fun anOldProblemIsGoneAfterTheNextBackup() = runTest(main) {
        val model = signedIn()
        server.problem = SyncProblem.OFFLINE
        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()
        server.problem = null

        model.backUp()
        runCurrent()

        assertNull(model.now.problem)
    }

    @Test
    fun signingOutKeepsTheTasksWhenAsked() = runTest(main) {
        val model = signedIn()
        server.problem = SyncProblem.OFFLINE

        model.signOut(proof, TasksHere.KEEP)
        runCurrent()

        assertEquals(0, erased + disconnected)
        assertNull(model.now.backup.user)
    }

    @Test
    fun anAccountThatCouldNotBeDeletedIsStillThere() = runTest(main) {
        val model = signedIn()
        fun problemAfterDelete(): AccountProblem? {
            model.deleteAccount(proof)
            runCurrent()
            return model.now.problem
        }

        isOnline = false
        assertEquals(AccountProblem.DELETE_OFFLINE, problemAfterDelete())
        assertEquals(emptyList(), logger.entries)

        isOnline = true
        status = HttpStatusCode.BadRequest
        assertEquals(AccountProblem.NOT_DELETED, problemAfterDelete())
        assertEquals("ACCOUNT_NOT_DELETED PROBLEM=OTHER STATUS=400", logger.entries.single().text)
        assertNotNull(sessions.saved)
        assertEquals(0, forgotten)

        status = HttpStatusCode.OK
        assertNull(problemAfterDelete())
        assertNull(sessions.saved)
        assertEquals(1, forgotten)
    }

    /** The server refuses the old login at the next request, whatever that one is for. */
    private fun TestScope.withEndedLogin(): AccountViewModel = signedIn().also {
        clock.instant += 1.days
        status = HttpStatusCode.BadRequest
        it.deleteAccount(proof)
        runCurrent()
        assertEquals(true, it.now.backup.isOver)
    }

    @Test
    fun afterTheEndOfTheLoginTasksAreOnlyRemovedWithASecondYes() = runTest(main) {
        val model = withEndedLogin()
        unsent = 3

        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()
        assertEquals(3, model.now.tasksAtRisk)
        assertEquals(0, erased + disconnected + forgotten)
        assertNotNull(sessions.saved)

        model.forgetTasksAtRisk()
        runCurrent()
        assertNull(model.now.tasksAtRisk)

        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()
        model.signOut(proof, TasksHere.REMOVE_FOR_GOOD)
        runCurrent()
        assertNull(model.now.tasksAtRisk)
        assertEquals(listOf(1, 1, 1), listOf(erased, disconnected, forgotten))
        assertNull(sessions.saved)
    }

    @Test
    fun afterTheEndOfTheLoginTheTasksCanStay() = runTest(main) {
        val model = withEndedLogin()
        unsent = 3
        model.signOut(proof, TasksHere.REMOVE)
        runCurrent()

        model.signOut(proof, TasksHere.KEEP)
        runCurrent()

        assertNull(model.now.tasksAtRisk)
        assertEquals(0, erased + disconnected)
        assertNull(sessions.saved)
    }
}

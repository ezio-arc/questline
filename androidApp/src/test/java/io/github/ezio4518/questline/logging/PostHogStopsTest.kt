package io.github.ezio4518.questline.logging

import com.posthog.PostHogFeatureFlagsCallback
import com.posthog.PostHogFeatureFlagsLoaded
import io.github.ezio4518.questline.core.data.Stoppable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostHogStopsTest {
    private val questions = Channel<PostHogFeatureFlagsCallback>(Channel.UNLIMITED)

    @Volatile
    private var flags = emptySet<String>()
    private val client = PostHogClient(waiting = { File("none") }) {
        fakePostHog { function, values ->
            when (function) {
                "isFeatureEnabled" -> values.first() in flags
                "reloadFeatureFlags" ->
                    questions.trySend(values.first() as PostHogFeatureFlagsCallback).let { }

                else -> null
            }
        }
    }

    private fun TestScope.stops() = PostHogStops(client, build = 7, backgroundScope)

    /** The client works on a thread of its own, and a test would skip the wait for it. */
    private fun TestScope.askInRealTime(stops: PostHogStops) =
        async(Dispatchers.Default) { stops.refresh() }

    private fun PostHogFeatureFlagsCallback.answer(hasErrors: Boolean = false) =
        loaded(PostHogFeatureFlagsLoaded(emptyMap(), hasErrors))

    @Test
    fun aNewAnswerIsThereWhenTheQuestionIsDone() = runTest {
        val stops = stops()
        assertEquals(emptySet<Stoppable>(), stops.stopped.first())

        val question = askInRealTime(stops)
        flags = setOf("stop-panel-7")
        questions.receive().answer()

        assertTrue(question.await())
        assertEquals(setOf(Stoppable.PANEL), stops.stopped.first())
    }

    @Test
    fun anAnswerWithErrorsIsNone() = runTest {
        val question = askInRealTime(stops())
        questions.receive().answer(hasErrors = true)

        assertFalse(question.await())
    }

    @Test
    fun anAnswerCountsAlsoAfterTheUserLeft() = runTest {
        val stops = stops()
        stops.stopped.first()

        val question = launch { stops.refresh() }
        val callback = questions.receive()
        question.cancelAndJoin()
        flags = setOf("stop-sync")
        callback.answer()

        assertEquals(setOf(Stoppable.SYNC), stops.stopped.first { it.isNotEmpty() })
    }
}

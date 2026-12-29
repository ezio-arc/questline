package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.sync.SyncStore
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.withIndex

/** Several quick changes go to the server together. */
private val PAUSE = 2.seconds

/** Notices what the user changed on this phone and the server doesn't have yet. */
class OwnChanges(
    private val tasks: TaskRepository,
    private val settings: SettingsRepository,
    private val inbox: InboxRepository,
    private val store: SyncStore,
    private val backup: Backup,
    private val logger: Logger,
    private val pause: Duration = PAUSE
) {
    /**
     * Calls [onChange] for as long as the caller waits. It gets false for what was left from before
     * the app started.
     */
    suspend fun follow(onChange: suspend (isNew: Boolean) -> Unit) =
        combine(tasks.state, settings.settings, inbox.changes, backup.isOn) { _, _, _, isOn ->
            isOn
        }
            .withIndex().collectLatest { (index, isOn) ->
                if (!isOn) return@collectLatest
                delay(pause)
                if (hasChanges()) onChange(index > 0)
            }

    // It runs for as long as the app, so one row that can't be read must not end the app.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun hasChanges(): Boolean = try {
        store.changes().isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(Event.CHANGES_NOT_READ, e)
        false
    }
}

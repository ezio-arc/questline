package io.github.ezio4518.questline.core.analytics

import kotlinx.serialization.Serializable

/**
 * What the usage numbers need again after a restart.
 *
 * @property id a random one for this installation. Null until something is sent.
 * @property flags the names that were on in the last answer, so that a stop also holds offline.
 */
@Serializable
data class UsageNotes(val id: String? = null, val flags: Set<String> = emptySet())

/** Port for the place where the [UsageNotes] are kept. */
interface UsageNotesStore {
    suspend fun read(): UsageNotes

    suspend fun write(notes: UsageNotes)
}

package io.github.ezio4518.questline.core.data

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

// Whether this phone wins when both sides changed the same fields of a row. The parameters are the
// ones that MergeRules asks for.

internal const val PLACED_AT = "placedAt"
internal const val UPDATED_AT = "updatedAt"
internal const val DELETED_AT = "deletedAt"
internal const val MAIN_DONE = "mainDone"

/** What decides about the place of a task. A rollover and the user can both change it. */
internal val PLACE = setOf(
    "plannedDate",
    "tier",
    "rank",
    "pushCount",
    "needsDecision",
    "overdue",
    "untouchedDays",
    PLACED_AT
)

/** Fields of a task that only make sense together. */
internal val TASK_GROUPS = listOf(PLACE, setOf("status", "outcome", "closedAt"))

/** For the place, only the time when the user chose it counts. */
internal fun isMyTaskLater(group: Set<String>, mine: JsonObject, theirs: JsonObject): Boolean =
    if (group == PLACE) mine.placedAt() > theirs.placedAt() else isMineLater(group, mine, theirs)

@Suppress("UnusedParameter")
internal fun isMineLater(group: Set<String>, mine: JsonObject, theirs: JsonObject): Boolean =
    mine.instant(UPDATED_AT) > theirs.instant(UPDATED_AT)

/** Both phones closed the day, and each knew only what was done on it by then. */
@Suppress("UnusedParameter")
internal fun isMoreDoneHere(group: Set<String>, mine: JsonObject, theirs: JsonObject): Boolean {
    fun JsonObject.done() = getValue(MAIN_DONE).jsonPrimitive.int
    return mine.done() > theirs.done()
}

private const val STATUS = "status"

/** What the user decided about an item of the inbox. */
private val DECISIONS = setOf(STATUS, "taskId")
private val INBOX_TEXTS = setOf("title", "url", "tags")

/**
 * Two devices can find one item before they sync. The one where the user did nothing with it yet must
 * not bring it back.
 */
internal fun isMineDecided(group: Set<String>, mine: JsonObject, theirs: JsonObject): Boolean {
    val field = group.single()
    if (field !in DECISIONS) return isMineLater(group, mine, theirs)
    fun JsonObject.isUndecided() =
        this[field].let { it == JsonNull || it == JsonPrimitive(InboxStatus.OPEN.name) }
    return when {
        mine.isUndecided() -> theirs.isUndecided() && isMineLater(group, mine, theirs)
        theirs.isUndecided() -> true
        else -> isMineLater(group, mine, theirs)
    }
}

/** One device can take an item away while another one, which doesn't know yet, gets a new title. */
internal fun JsonObject.withoutTextWhenGone(): JsonObject {
    if (this[STATUS] != JsonPrimitive(InboxStatus.GONE.name)) return this
    return JsonObject(this + INBOX_TEXTS.associateWith { JsonPrimitive("") })
}

internal fun isMineLaterDay(group: Set<String>, mine: JsonObject, theirs: JsonObject): Boolean {
    val field = group.single()
    return mine[field].day().orEmpty() > theirs[field].day().orEmpty()
}

/**
 * A phone whose clock was once ahead has such a day. It would beat every real one until then, and no
 * phone would close a day any more.
 */
internal fun JsonElement.isAfterTomorrow(now: Instant): Boolean {
    val tomorrow = (now + 1.days).toLocalDateTime(TimeZone.UTC).date
    return day().orEmpty() > tomorrow.toString()
}

/** "null" is text here and sorts after every date, so it is asked for by itself. */
private fun JsonElement?.day(): String? = this?.jsonPrimitive?.takeIf { it.isString }?.content

private fun JsonObject.placedAt(): Instant {
    val field = if (PLACED_AT in this) PLACED_AT else UPDATED_AT
    return instant(field)
}

internal fun JsonObject.instant(field: String): Instant =
    Instant.parse(getValue(field).jsonPrimitive.content)

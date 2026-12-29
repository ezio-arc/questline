package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.sync.MergeRules
import io.github.ezio4518.questline.core.sync.merge
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** The other phone moved this task, and its push history says so already. */
internal fun JsonObject.isMovedBy(theirs: JsonObject, base: JsonObject?): Boolean =
    PLACE.any { theirs[it] != base?.get(it) } &&
        // An older app sends no time for the place.
        (PLACE - PLACED_AT).all { this[it] == theirs[it] }

/**
 * Keeps the fields that only a newer version of the app knows. An empty one that [base] doesn't have
 * is left out, or the first sync after an update would send every row that an older app made.
 */
internal fun JsonObject.over(base: JsonObject?): JsonObject {
    if (base == null) return this
    return JsonObject(base + filter { (field, value) -> value != JsonNull || field in base })
}

internal val JsonObject.isDeleted: Boolean
    get() = this[DELETED_AT].let { it != null && it != JsonNull }

internal fun JsonObject.hasStatus(status: StoredStatus): Boolean =
    this["status"] == JsonPrimitive(status.name)

/**
 * Does to [onto] what was done between [from] and [to], and leaves everything else in it alone.
 *
 * @param from null when nothing was there before.
 * @param together fields that only make sense as a group.
 */
internal fun <T> KSerializer<T>.replay(
    from: T?,
    to: T,
    onto: T,
    together: List<Set<String>> = emptyList()
): T {
    fun body(row: T) = rowJson.encodeToJsonElement(this, row).jsonObject
    val rules = MergeRules(together) { _, _, _ -> true }
    val row = merge(base = from?.let(::body), mine = body(to), theirs = body(onto), rules)
    return rowJson.decodeFromJsonElement(this, row)
}

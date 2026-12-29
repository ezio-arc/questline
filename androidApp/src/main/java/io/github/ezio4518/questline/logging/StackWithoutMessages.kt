package io.github.ezio4518.questline.logging

import java.util.Collections
import java.util.IdentityHashMap

/** Also ends the copy of an exception that names itself as its cause. */
private const val MAX_EXCEPTIONS = 20

/** What went wrong and where, without the messages, because those can repeat a task title. */
internal fun Throwable.stackWithoutMessages(): String =
    withoutMessages().stackTraceToString().trimEnd()

/** The same for a report that needs a [Throwable]. Its message is only the type. */
internal fun Throwable.withoutMessages(): Throwable = if (this is CrashWithoutMessage) {
    this
} else {
    copy(Collections.newSetFromMap(IdentityHashMap())) ?: this
}

internal class CrashWithoutMessage(private val type: String, cause: Throwable? = null) :
    Exception(type, cause) {
    override fun toString(): String = type
}

/** @return null for one that is in [copied] already. */
private fun Throwable.copy(copied: MutableSet<Throwable>): Throwable? {
    if (copied.size == MAX_EXCEPTIONS || !copied.add(this)) return null
    val copy = CrashWithoutMessage(javaClass.name, cause?.copy(copied))
    copy.stackTrace = stackTrace
    suppressed.mapNotNull { it.copy(copied) }.forEach(copy::addSuppressed)
    return copy
}

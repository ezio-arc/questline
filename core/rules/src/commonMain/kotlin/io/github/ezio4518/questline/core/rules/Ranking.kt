package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate

/** Two devices that add a task offline can give both the same rank. The id then decides on each. */
val BY_RANK: Comparator<Task> = compareBy({ it.rank }, { it.id.value })

/** A rank that sorts after [above] and before [below]. Null means the end of the list. */
fun rankBetween(above: Rank?, below: Rank?): Rank {
    require(above == null || below == null || above < below) { "No rank fits between these two" }
    if (above != null && below == null) return Rank(textAfter(above.value))
    return Rank(textBetween(above?.value.orEmpty(), below?.value))
}

/**
 * One step up, as when counting. Lists mostly grow at the end, and going to the middle of what is
 * left would make the ranks there longer and longer.
 */
private fun textAfter(text: String): String {
    val step = text.indexOfLast { it != LAST }
    if (step == -1) return text + FIRST + FIRST + SECOND
    val zeros = text.length - step - 1
    val end = if (zeros == 0) "" else "$SECOND".padStart(zeros, FIRST)
    return text.take(step) + Rank.ALPHABET[Rank.ALPHABET.indexOf(text[step]) + 1] + end
}

/** Reads both texts as fractions, so "a" is 0.a, and finds a short one in between. */
private fun textBetween(above: String, below: String?): String {
    val shared = below?.indices?.firstOrNull { above.getOrElse(it) { FIRST } != below[it] } ?: 0
    if (below != null && shared > 0) {
        return below.take(shared) + textBetween(above.drop(shared), below.drop(shared))
    }
    val low = above.firstOrNull()?.let(Rank.ALPHABET::indexOf) ?: 0
    val high = below?.firstOrNull()?.let(Rank.ALPHABET::indexOf) ?: Rank.ALPHABET.length
    return when {
        high - low > 1 -> Rank.ALPHABET[(low + high) / 2].toString()
        below != null && below.length > 1 -> below.take(1)
        else -> Rank.ALPHABET[low] + textBetween(above.drop(1), null)
    }
}

private val FIRST = Rank.ALPHABET.first()
private val SECOND = Rank.ALPHABET[1]
private val LAST = Rank.ALPHABET.last()

/** Moves these tasks above everything planned for [date] in their tiers, and keeps their order. */
internal fun List<Task>.placedOnTop(date: LocalDate, state: State): List<Task> =
    groupBy { it.tier }.flatMap { (tier, moved) ->
        var below = state.ranks(date, tier, except = moved).minOrNull()
        moved.asReversed().map { task ->
            val rank = rankBetween(null, below)
            below = rank
            task.copy(plannedDate = date, rank = rank)
        }.asReversed()
    }

/** Moves these tasks below everything planned for [date] in their tiers, and keeps their order. */
internal fun List<Task>.placedAtBottom(date: LocalDate?, state: State): List<Task> =
    groupBy { it.tier }.flatMap { (tier, moved) ->
        var above = state.ranks(date, tier, except = moved).maxOrNull()
        moved.map { task ->
            val rank = rankBetween(above, null)
            above = rank
            task.copy(plannedDate = date, rank = rank)
        }
    }

/**
 * Puts these tasks into the Vault, which shows the last one on top. Leaving the day is a decision,
 * so nothing of the old count stays, and the way back out leads to Side Quest.
 */
internal fun List<Task>.placedInVault(state: State): List<Task> =
    asReversed().map { it.withoutCount().copy(tier = Tier.SIDE) }.placedAtBottom(null, state)

internal fun Task.withoutCount(): Task =
    copy(pushCount = 0, needsDecision = false, overdue = false, untouchedDays = 0)

internal fun State.ranks(date: LocalDate?, tier: Tier, except: List<Task>): List<Rank> {
    val moved = except.map { it.id }.toSet()
    return tasks.filter { it.isInList(date, tier) && it.id !in moved }.map { it.rank }
}

/** The Vault is one list for all tiers. */
internal fun Task.isInList(date: LocalDate?, tier: Tier): Boolean =
    plannedDate == date && (date == null || this.tier == tier)

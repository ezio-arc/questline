package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.EventItem

private val VERBS = setOf("pay", "call", "submit", "buy", "book")

/** `Book club` and `Call centre shift` are names. */
private val NO_OBJECTS = setOf("club", "fair", "launch", "reading", "centre", "center", "day")

/** Whether it is something to do and not somewhere to be, as "Pay rent" with nobody invited. */
fun EventItem.soundsLikeTask(): Boolean {
    val words = Regex("\\S+").findAll(title.lowercase())
        .map { word -> word.value.trimEnd { !it.isLetterOrDigit() } }.toList()
    return !hasGuests &&
        words.size > 1 &&
        words.first() in VERBS &&
        words[1] !in NO_OBJECTS
}

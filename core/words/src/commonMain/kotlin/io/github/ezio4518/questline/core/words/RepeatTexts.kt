package io.github.ezio4518.questline.core.words

import kotlinx.datetime.LocalDate

/** `Delete?`. */
fun asQuestion(action: String): String = "$action?"

fun Words.whichOnes(isOneTask: Boolean): String {
    val what = if (isOneTask) "This task repeats." else "Some of these tasks repeat."
    return "$what After “$onlyThisOne”, the next one still comes. “$allOfThem” ends the repeat."
}

/** `Deleted. The next one is tomorrow`. */
fun withNext(done: String, next: LocalDate, today: LocalDate): String =
    "$done. The next one is ${next.inSentence(today)}"

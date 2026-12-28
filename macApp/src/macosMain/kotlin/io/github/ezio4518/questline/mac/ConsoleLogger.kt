package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.LogEntry
import io.github.ezio4518.questline.core.logging.Logger

/** To be read by starting the app from the Terminal. */
class ConsoleLogger : Logger {
    // The message of a cause is left out, because it can hold what the user typed.
    override fun log(entry: LogEntry) {
        println(
            listOfNotNull(
                entry.level,
                entry.text,
                entry.cause?.let {
                    it::class.simpleName
                }
            ).joinToString(" ")
        )
    }
}

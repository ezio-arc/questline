package io.github.ezio4518.questline.logging

import java.lang.Thread.UncaughtExceptionHandler

/** Takes the messages out of a crash before [next] reports it, as they can repeat a task title. */
internal class CrashesWithoutText private constructor(private val next: UncaughtExceptionHandler) :
    UncaughtExceptionHandler {
    /** Made early, because a crash can leave no memory for another one. */
    private val unknown = CrashWithoutMessage("unknown")

    override fun uncaughtException(thread: Thread, crash: Throwable) =
        next.uncaughtException(thread, crash.forReport())

    // Without a call of the next handler, Android wouldn't even end the app.
    @Suppress("TooGenericExceptionCaught")
    private fun Throwable.forReport(): Throwable = try {
        // Its message holds only sizes, and Crashlytics looks for the type.
        if (this is OutOfMemoryError) this else withoutMessages()
    } catch (_: Throwable) {
        unknown
    }

    companion object {
        /** To be called again after a library has set a handler of its own. */
        fun putOnTop() {
            val top = Thread.getDefaultUncaughtExceptionHandler() ?: return
            if (top is CrashesWithoutText) return
            Thread.setDefaultUncaughtExceptionHandler(CrashesWithoutText(top))
        }
    }
}

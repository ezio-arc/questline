package io.github.ezio4518.questline.logging

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.logging.LogEntry
import io.github.ezio4518.questline.core.logging.LogLevel
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.isPublished
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Port for the service that collects the crashes. */
internal interface CrashService {
    var isOn: Boolean

    fun log(line: String)

    fun record(crash: Throwable)

    fun deleteUnsent()
}

/** Sends crashes to [service], for as long as the user agrees to share the usage. */
class CrashReports internal constructor(private val service: CrashService) {
    fun startIn(scope: CoroutineScope, settings: SettingsRepository) {
        scope.launch {
            settings.settings.map { it.shareUsage }.distinctUntilChanged().collect { isAgreed ->
                service.isOn = isAgreed
                if (!isAgreed) service.deleteUnsent()
            }
        }
    }

    /**
     * The lines before a crash go into its report. An error is a report of its own. While the
     * service is off, it would keep both and send them once it is on again.
     */
    fun loggerAbove(next: Logger): Logger = Logger { entry ->
        next.log(entry)
        if (service.isOn) report(entry)
    }

    private fun report(entry: LogEntry) {
        if (entry.level != LogLevel.DEBUG) service.log(entry.text)
        if (entry.level == LogLevel.ERROR) {
            entry.cause?.let { service.record(it.withoutMessages()) }
        }
    }

    companion object {
        /** Null in a build that no user gets, and in one without `google-services.json`. */
        fun of(context: Context): CrashReports? {
            val isConnected = FirebaseApp.getApps(context).isNotEmpty()
            if (!isConnected || !context.isPublished) return null
            return CrashReports(Crashlytics(FirebaseCrashlytics.getInstance()))
        }
    }
}

private class Crashlytics(private val firebase: FirebaseCrashlytics) : CrashService {
    override var isOn: Boolean
        get() = firebase.isCrashlyticsCollectionEnabled
        set(value) {
            firebase.isCrashlyticsCollectionEnabled = value
        }

    override fun log(line: String) = firebase.log(line)

    override fun record(crash: Throwable) = firebase.recordException(crash)

    override fun deleteUnsent() = firebase.deleteUnsentReports()
}

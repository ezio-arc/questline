package io.github.ezio4518.questline

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val QUESTIONS_FILE = "questions"
private const val WAS_ASKED = "was_asked"
private const val COULD_ASK = "could_ask"

internal enum class PermissionAnswer {
    GIVEN,
    REFUSED,

    /** The user went back without an answer. */
    CLOSED,

    /** Android shows a question only twice. After that, only its settings are left. */
    NOT_SHOWN
}

/**
 * Android says only whether the permission is there, and whether the app should give a reason before
 * it asks again. That is true after the first no, and false before it and after the second one.
 */
internal fun permissionAnswer(
    isGiven: Boolean,
    couldAsk: Boolean,
    canAsk: Boolean,
    wasAsked: Boolean
): PermissionAnswer = when {
    isGiven -> PermissionAnswer.GIVEN
    couldAsk || canAsk -> PermissionAnswer.REFUSED
    wasAsked -> PermissionAnswer.NOT_SHOWN
    else -> PermissionAnswer.CLOSED
}

/** Android's own question for [permission]. Make one while the activity is being created. */
internal class PermissionQuestion(
    private val activity: ComponentActivity,
    private val permission: String,
    onAnswer: (PermissionAnswer) -> Unit
) {
    /** How it was before the question. Android can make the activity again while that is open. */
    private val before = activity.keep(permission)

    private val question = activity.registerForActivityResult(RequestPermission()) { isGiven ->
        onAnswer(
            permissionAnswer(
                isGiven = isGiven,
                couldAsk = before.getBoolean(COULD_ASK),
                canAsk = activity.shouldShowRequestPermissionRationale(permission),
                wasAsked = before.getBoolean(WAS_ASKED)
            )
        )
    }

    fun ask() {
        activity.lifecycleScope.launch {
            before.putBoolean(COULD_ASK, activity.shouldShowRequestPermissionRationale(permission))
            before.putBoolean(WAS_ASKED, withContext(Dispatchers.IO) { noteQuestion() })
            question.launch(permission)
        }
    }

    /** @return whether it was asked before. */
    private fun noteQuestion(): Boolean {
        val notes = activity.applicationContext
            .getSharedPreferences(QUESTIONS_FILE, Context.MODE_PRIVATE)
        return notes.getBoolean(permission, false).also {
            notes.edit { putBoolean(permission, true) }
        }
    }
}

/** Values that come back when Android makes the activity again. */
internal fun ComponentActivity.keep(key: String): Bundle {
    val values = savedStateRegistry.consumeRestoredStateForKey(key) ?: Bundle()
    savedStateRegistry.registerSavedStateProvider(key) { values }
    return values
}

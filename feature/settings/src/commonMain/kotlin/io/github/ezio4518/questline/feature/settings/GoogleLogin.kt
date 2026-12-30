package io.github.ezio4518.questline.feature.settings

import io.github.ezio4518.questline.core.sync.GoogleProof

sealed interface GoogleAnswer {
    class Proof(val proof: GoogleProof) : GoogleAnswer

    data object Cancelled : GoogleAnswer

    /** Google Play services or a Google account is missing. */
    data object Unavailable : GoogleAnswer

    data object Failed : GoogleAnswer
}

/** Lets the user choose a Google account. */
fun interface GoogleLogin {
    suspend fun ask(): GoogleAnswer

    /** Nobody is signed in any more, so the next [ask] must not take the same account by itself. */
    suspend fun forget() = Unit
}

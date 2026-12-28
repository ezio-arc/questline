package io.github.ezio4518.questline.core.sync

/** Shows the server who the user is. */
sealed interface GoogleProof {
    /**
     * Google's sheet on the phone gave it.
     *
     * @property nonce the raw one. Google got only its hash, which proves that both belong together.
     */
    class Token(val idToken: String, val nonce: String) : GoogleProof

    /**
     * It came back from [Supabase.googlePage].
     *
     * @property verifier shows that this app opened the page.
     */
    class Code(val code: String, val verifier: String) : GoogleProof
}

package io.github.ezio4518.questline.mac

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import platform.Foundation.NSURL

class GoogleOnMacTest {
    private fun refusal(query: String) = NSURL(string = "questline://login?$query").refusal()

    /** The pair from RFC 7636, appendix B. */
    @Test
    fun theBrowserGetsTheHashThatTheStandardAsksFor() = assertEquals(
        "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
        challengeOf("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
    )

    @Test
    fun aCodeIsNoRefusal() = assertNull(refusal("code=some-code"))

    @Test
    fun onlyTheUsersOwnNoIsACancel() {
        val byUser = "error=access_denied&error_description=The+user+denied+access"
        assertEquals(LoginRefusal.ACCESS_DENIED, refusal(byUser))
        assertEquals(
            LoginRefusal.SIGNUP_DISABLED,
            refusal("error=access_denied&error_code=signup_disabled")
        )
        assertEquals(LoginRefusal.OTHER, refusal("error=server_error&error_code=brand_new"))
    }
}

package io.github.ezio4518.questline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleStatusTest {
    @Test
    fun onlyTheNumberInFrontIsTheStatus() {
        assertEquals(16, statusIn("[16] Account reauth failed."))
        assertEquals(16, statusIn("16: Cannot find a matching credential."))
        assertNull(statusIn("activity is cancelled by the user."))
        assertNull(statusIn("2 accounts"))
        assertNull(statusIn(null))
    }
}

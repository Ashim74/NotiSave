package com.droidnova.notificationhistory.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FindCodeTest {

    @Test
    fun `finds the one-time code next to a code word`() {
        assertEquals("482913", findCode("Your OTP is 482913. Do not share it."))
        assertEquals("7731", findCode("Use code 7731 to log in"))
        assertEquals("552190", findCode("482913 नहीं, आपका OTP 552190 है".replace("482913 नहीं, ", "")))
    }

    @Test
    fun `no code word or several numbers copy the whole message`() {
        assertNull(findCode("Meet at 1830 near gate 4"))
        assertNull(findCode("OTP 1234 for order 99887766"))
        assertNull(findCode("Your code is ready"))
    }
}

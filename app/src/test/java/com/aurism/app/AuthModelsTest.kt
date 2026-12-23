package com.aurism.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthModelsTest {
    @Test
    fun validEmailAndPasswordPassValidation() {
        val result = validateAuthFields("person@example.com", "securepass123")
        assertEquals(true, result.isValid)
        assertNull(result.emailError)
        assertNull(result.passwordError)
    }

    @Test
    fun blankEmailIsRejected() {
        val result = validateAuthFields(" ", "securepass123")
        assertFalse(result.isValid)
        assertEquals("Enter your email address", result.emailError)
    }

    @Test
    fun malformedEmailIsRejected() {
        val result = validateAuthFields("not-an-email", "securepass123")
        assertFalse(result.isValid)
        assertEquals("Enter a valid email address", result.emailError)
    }

    @Test
    fun shortPasswordIsRejected() {
        val result = validateAuthFields("person@example.com", "short")
        assertFalse(result.isValid)
        assertEquals("Password must be at least 8 characters", result.passwordError)
    }
}

package com.example.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureMediaVaultTest {
    @Test
    fun pinMustContainSixToTwelveDigits() {
        assertTrue(SecureMediaVault.isValidPin("123456"))
        assertTrue(SecureMediaVault.isValidPin("123456789012"))
        assertFalse(SecureMediaVault.isValidPin("12345"))
        assertFalse(SecureMediaVault.isValidPin("1234567890123"))
        assertFalse(SecureMediaVault.isValidPin("12345a"))
        assertFalse(SecureMediaVault.isValidPin(""))
    }
}

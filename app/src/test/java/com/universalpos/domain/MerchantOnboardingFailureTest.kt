package com.universalpos.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantOnboardingFailureTest {
    @Test
    fun mapsHttpFailuresToSafeMessages() {
        assertTrue(MerchantOnboardingFailure.messageForHttpStatus(401).contains("session"))
        assertTrue(MerchantOnboardingFailure.messageForHttpStatus(403).contains("session"))
        assertTrue(MerchantOnboardingFailure.messageForHttpStatus(404).contains("merchant profile"))
        assertTrue(MerchantOnboardingFailure.messageForHttpStatus(409).contains("current status"))
        assertTrue(MerchantOnboardingFailure.messageForHttpStatus(422).contains("invalid"))
        assertTrue(MerchantOnboardingFailure.messageForHttpStatus(500).contains("server"))
        assertTrue(MerchantOnboardingFailure.messageForHttpStatus(418).contains("418"))
    }

    @Test
    fun saveAndSubmitFailuresAreClearlyDistinguished() {
        val networkFailure = IllegalStateException("connection timed out")
        val saveMessage = MerchantOnboardingFailure.messageForSaveFailure(networkFailure)
        val submitMessage = MerchantOnboardingFailure.messageForSubmitFailure(networkFailure)

        assertTrue(saveMessage.contains("couldn't connect to save", ignoreCase = true))
        assertTrue(submitMessage.contains("details were saved", ignoreCase = true))
        assertTrue(submitMessage.contains("submission service", ignoreCase = true))
    }

    @Test
    fun neverLeaksRawBackendExceptionDetails() {
        val failure = IllegalStateException("SQL password token secret")
        val messages = listOf(
            MerchantOnboardingFailure.messageForSaveFailure(failure),
            MerchantOnboardingFailure.messageForSubmitFailure(failure),
            MerchantOnboardingFailure.messageForHttpStatus(500)
        )
        messages.forEach {
            assertFalse(it.contains("password", ignoreCase = true))
            assertFalse(it.contains("token", ignoreCase = true))
            assertFalse(it.contains("SQL", ignoreCase = true))
            assertFalse(it.contains("secret", ignoreCase = true))
        }
    }
}

package com.universalpos.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MerchantOnboardingFailureTest {
    @Test
    fun mapsAuthenticationAndAuthorizationFailures() {
        val expected = "Your session may have expired. Sign in again, then retry."
        assertEquals(expected, MerchantOnboardingFailure.messageForHttpStatus(401))
        assertEquals(expected, MerchantOnboardingFailure.messageForHttpStatus(403))
    }

    @Test
    fun mapsMissingProfileConflictAndValidationFailures() {
        assertEquals(
            "We couldn't find your merchant profile. Please sign out and sign in again. If this continues, contact support.",
            MerchantOnboardingFailure.messageForHttpStatus(404)
        )
        assertEquals(
            "Your profile cannot be submitted in its current status. Refresh your profile or contact support.",
            MerchantOnboardingFailure.messageForHttpStatus(409)
        )
        assertEquals(
            "Some details are missing or invalid. Check your business name, contact name and Kenyan mobile number.",
            MerchantOnboardingFailure.messageForHttpStatus(422)
        )
    }

    @Test
    fun mapsServerAndUnexpectedFailuresWithoutExposingBackendDetails() {
        val serverMessage = MerchantOnboardingFailure.messageForHttpStatus(500)
        assertEquals(
            "Our service couldn't process your submission right now. Your details are saved on this screen. Please try again shortly.",
            serverMessage
        )
        assertEquals(
            "We couldn't submit your profile right now. Please try again.",
            MerchantOnboardingFailure.messageForHttpStatus(418)
        )
        listOf(serverMessage, MerchantOnboardingFailure.messageForHttpStatus(418)).forEach {
            assertEquals(false, it.contains("SQL", ignoreCase = true))
            assertEquals(false, it.contains("token", ignoreCase = true))
            assertEquals(false, it.contains("exception", ignoreCase = true))
        }
    }
}

package com.universalpos.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantSignupValidatorTest {
    @Test
    fun normalizesKenyanMobileNumbers() {
        assertEquals("+254712345678", MerchantSignupValidator.normalizeKenyanPhone("0712345678"))
        assertEquals("+254112345678", MerchantSignupValidator.normalizeKenyanPhone("0112345678"))
        assertEquals("+254712345678", MerchantSignupValidator.normalizeKenyanPhone("+254 712 345 678"))
        assertEquals("+254712345678", MerchantSignupValidator.normalizeKenyanPhone("254712345678"))
    }

    @Test
    fun rejectsNonKenyanOrMalformedPhoneNumbers() {
        listOf("", "071234567", "07123456789", "+15551234567", "254612345678", "07ABC45678").forEach {
            assertEquals(null, MerchantSignupValidator.normalizeKenyanPhone(it))
        }
    }

    @Test
    fun validatesAndNormalizesMerchantDetails() {
        val result = MerchantSignupValidator.validate(
            MerchantSignupInput(
                businessName = "  Acme Stores ",
                contactName = " Stephen Owner ",
                email = " OWNER@EXAMPLE.COM ",
                phoneNumber = "0712345678",
                password = "StrongPass123",
                confirmPassword = "StrongPass123"
            )
        )
        assertTrue(result is MerchantSignupValidation.Valid)
        val value = (result as MerchantSignupValidation.Valid).value
        assertEquals("Acme Stores", value.businessName)
        assertEquals("Stephen Owner", value.contactName)
        assertEquals("owner@example.com", value.email)
        assertEquals("+254712345678", value.phoneNumber)
    }

    @Test
    fun rejectsWeakPasswordAndMismatch() {
        val short = MerchantSignupValidator.validate(validInput(password = "short"))
        assertEquals(MerchantSignupError.PASSWORD_TOO_SHORT, (short as MerchantSignupValidation.Invalid).error)

        val mismatch = MerchantSignupValidator.validate(validInput(confirmPassword = "DifferentPass123"))
        assertEquals(MerchantSignupError.PASSWORD_MISMATCH, (mismatch as MerchantSignupValidation.Invalid).error)
    }

    @Test
    fun rejectsInvalidEmailAndOverlongBusinessName() {
        val badEmail = MerchantSignupValidator.validate(validInput(email = "not-an-email"))
        assertEquals(MerchantSignupError.INVALID_EMAIL, (badEmail as MerchantSignupValidation.Invalid).error)

        val longName = MerchantSignupValidator.validate(validInput(businessName = "x".repeat(81)))
        assertEquals(MerchantSignupError.BUSINESS_NAME_TOO_LONG, (longName as MerchantSignupValidation.Invalid).error)
    }

    private fun validInput(
        businessName: String = "Acme Stores",
        contactName: String = "Stephen Owner",
        email: String = "owner@example.com",
        phoneNumber: String = "0712345678",
        password: String = "StrongPass123",
        confirmPassword: String = password
    ) = MerchantSignupInput(businessName, contactName, email, phoneNumber, password, confirmPassword)
}

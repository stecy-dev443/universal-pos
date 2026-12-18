package com.universalpos

import com.universalpos.domain.PaymentRequestValidator
import com.universalpos.domain.ValidationError
import com.universalpos.domain.ValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentRequestValidatorTest {
    @Test
    fun parsesWholeAndDecimalAmountsAsMinorUnits() {
        assertEquals(100L, PaymentRequestValidator.parseKesToMinorUnits("1"))
        assertEquals(1250L, PaymentRequestValidator.parseKesToMinorUnits("12.5"))
        assertEquals(1255L, PaymentRequestValidator.parseKesToMinorUnits("12.55"))
        assertEquals(100L, PaymentRequestValidator.parseKesToMinorUnits(" 1.00 "))
    }

    @Test
    fun rejectsInvalidOrUnsafeAmounts() {
        listOf("", "0", "0.00", "0.01", "0.50", "-1", "+1", "1,000", "KES 10", "1.234", "1e3", ".50", "1.", "99999999999999999999")
            .forEach { assertNull("Expected '$it' to be rejected", PaymentRequestValidator.parseKesToMinorUnits(it)) }
    }

    @Test
    fun trimsItemAndReturnsValidatedMinorUnits() {
        val result = PaymentRequestValidator.validate("  Coffee  ", "150.00")
        assertTrue(result is ValidationResult.Valid)
        val valid = result as ValidationResult.Valid
        assertEquals("Coffee", valid.request.itemDescription)
        assertEquals(15000L, valid.request.amountMinor)
    }

    @Test
    fun rejectsBlankAndOverlongItemDescriptions() {
        val blank = PaymentRequestValidator.validate("  ", "10")
        assertEquals(ValidationError.EMPTY_ITEM, (blank as ValidationResult.Invalid).error)

        val tooLong = PaymentRequestValidator.validate("x".repeat(121), "10")
        assertEquals(ValidationError.ITEM_TOO_LONG, (tooLong as ValidationResult.Invalid).error)
    }

    @Test
    fun validatesCustomerEmailForHostedCheckout() {
        listOf("customer@example.com", "shop+receipt@domain.co.ke").forEach {
            assertTrue(PaymentRequestValidator.isValidCustomerEmail(it))
        }
        listOf("", "missing-at-sign", "name@", "@domain.com", "name @domain.com", "a".repeat(250) + "@x.com")
            .forEach { assertTrue(!PaymentRequestValidator.isValidCustomerEmail(it)) }
    }

    @Test
    fun rejectsInvalidAmountEvenWhenItemIsValid() {
        val result = PaymentRequestValidator.validate("Coffee", "0")
        assertEquals(ValidationError.INVALID_AMOUNT, (result as ValidationResult.Invalid).error)
    }
}

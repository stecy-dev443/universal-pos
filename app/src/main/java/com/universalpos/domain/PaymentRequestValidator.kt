package com.universalpos.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Validates merchant-entered payment requests before they reach a payment provider.
 * Amounts are represented as integer minor units to avoid floating-point money errors.
 */
object PaymentRequestValidator {
    private const val MAX_ITEM_LENGTH = 120
    private val amountPattern = Regex("^\\d+(?:\\.\\d{1,2})?$")
    private val emailPattern = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun validate(itemDescription: String, amountText: String): ValidationResult {
        val item = itemDescription.trim()
        if (item.isEmpty()) return ValidationResult.Invalid(ValidationError.EMPTY_ITEM)
        if (item.length > MAX_ITEM_LENGTH) {
            return ValidationResult.Invalid(ValidationError.ITEM_TOO_LONG)
        }

        val amountMinor = parseKesToMinorUnits(amountText)
            ?: return ValidationResult.Invalid(ValidationError.INVALID_AMOUNT)

        return ValidationResult.Valid(
            ValidatedPaymentRequest(itemDescription = item, amountMinor = amountMinor)
        )
    }

    fun isValidCustomerEmail(input: String): Boolean {
        val email = input.trim()
        return email.length <= 254 && emailPattern.matches(email)
    }

    /**
     * Accepts plain decimal KES input with up to two decimal places.
     * Rejects signs, grouping separators, currency symbols, exponents, zero, and overflow.
     */
    fun parseKesToMinorUnits(input: String): Long? {
        val normalized = input.trim()
        if (normalized.isEmpty() || normalized.length > 20 || !amountPattern.matches(normalized)) {
            return null
        }

        return try {
            val minorUnits = BigDecimal(normalized)
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact()
            minorUnits.takeIf { it >= 100L }
        } catch (_: ArithmeticException) {
            null
        } catch (_: NumberFormatException) {
            null
        }
    }
}

data class ValidatedPaymentRequest(
    val itemDescription: String,
    val amountMinor: Long
)

sealed class ValidationResult {
    data class Valid(val request: ValidatedPaymentRequest) : ValidationResult()
    data class Invalid(val error: ValidationError) : ValidationResult()
}

enum class ValidationError {
    EMPTY_ITEM,
    ITEM_TOO_LONG,
    INVALID_AMOUNT
}

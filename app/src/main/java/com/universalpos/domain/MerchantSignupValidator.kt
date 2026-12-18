package com.universalpos.domain

data class MerchantSignupInput(
    val businessName: String,
    val contactName: String,
    val email: String,
    val phoneNumber: String,
    val password: String,
    val confirmPassword: String
)

data class ValidatedMerchantSignup(
    val businessName: String,
    val contactName: String,
    val email: String,
    val phoneNumber: String,
    val password: String
)

sealed interface MerchantSignupValidation {
    data class Valid(val value: ValidatedMerchantSignup) : MerchantSignupValidation
    data class Invalid(val error: MerchantSignupError) : MerchantSignupValidation
}

enum class MerchantSignupError {
    BUSINESS_NAME_REQUIRED,
    BUSINESS_NAME_TOO_LONG,
    CONTACT_NAME_REQUIRED,
    CONTACT_NAME_TOO_LONG,
    INVALID_EMAIL,
    INVALID_KENYAN_PHONE,
    PASSWORD_TOO_SHORT,
    PASSWORD_TOO_LONG,
    PASSWORD_MISMATCH
}

object MerchantSignupValidator {
    private val emailPattern = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validate(input: MerchantSignupInput): MerchantSignupValidation {
        val businessName = input.businessName.trim()
        val contactName = input.contactName.trim()
        val email = input.email.trim().lowercase()
        val phone = normalizeKenyanPhone(input.phoneNumber)
            ?: return MerchantSignupValidation.Invalid(MerchantSignupError.INVALID_KENYAN_PHONE)

        if (businessName.length < 2) return MerchantSignupValidation.Invalid(MerchantSignupError.BUSINESS_NAME_REQUIRED)
        if (businessName.length > 80) return MerchantSignupValidation.Invalid(MerchantSignupError.BUSINESS_NAME_TOO_LONG)
        if (contactName.length < 2) return MerchantSignupValidation.Invalid(MerchantSignupError.CONTACT_NAME_REQUIRED)
        if (contactName.length > 80) return MerchantSignupValidation.Invalid(MerchantSignupError.CONTACT_NAME_TOO_LONG)
        if (email.length > 254 || !emailPattern.matches(email)) return MerchantSignupValidation.Invalid(MerchantSignupError.INVALID_EMAIL)
        if (input.password.length < 12) return MerchantSignupValidation.Invalid(MerchantSignupError.PASSWORD_TOO_SHORT)
        if (input.password.length > 128) return MerchantSignupValidation.Invalid(MerchantSignupError.PASSWORD_TOO_LONG)
        if (input.password != input.confirmPassword) return MerchantSignupValidation.Invalid(MerchantSignupError.PASSWORD_MISMATCH)

        return MerchantSignupValidation.Valid(
            ValidatedMerchantSignup(
                businessName = businessName,
                contactName = contactName,
                email = email,
                phoneNumber = phone,
                password = input.password
            )
        )
    }

    fun normalizeKenyanPhone(value: String): String? {
        val compact = value.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "")
        return when {
            compact.matches(Regex("^0[17]\\d{8}$")) -> "+254" + compact.drop(1)
            compact.matches(Regex("^254[17]\\d{8}$")) -> "+$compact"
            compact.matches(Regex("^\\+254[17]\\d{8}$")) -> compact
            else -> null
        }
    }
}

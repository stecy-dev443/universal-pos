package com.universalpos.domain

/**
 * A safe, user-facing submission failure. Never populate this with raw backend
 * payloads, credentials, SQL details, or exception text.
 */
class MerchantOnboardingException(val userMessage: String) : Exception(userMessage)

object MerchantOnboardingFailure {
    fun messageForHttpStatus(status: Int): String = when (status) {
        401, 403 -> "Your session may have expired. Sign in again, then retry."
        404 -> "We couldn't find your merchant profile. Please sign out and sign in again. If this continues, contact support."
        409 -> "Your profile cannot be submitted in its current status. Refresh your profile or contact support."
        422 -> "Some details are missing or invalid. Check your business name, contact name and Kenyan mobile number."
        in 500..599 -> "Our service couldn't process your submission right now. Your details are saved on this screen. Please try again shortly."
        else -> "We couldn't submit your profile right now. Please try again."
    }
}

package com.universalpos.domain

/**
 * A safe, user-facing onboarding failure. Never expose raw backend payloads,
 * credentials, SQL details, or exception text to the merchant.
 */
class MerchantOnboardingException(val userMessage: String) : Exception(userMessage)

object MerchantOnboardingFailure {
    fun messageForHttpStatus(status: Int): String = when (status) {
        400, 422 -> "Some details are missing or invalid. Check your business name, contact name and Kenyan mobile number."
        401, 403 -> "Your session may have expired. Sign in again, then retry. Your entered details have been retained."
        404 -> "We couldn't find your merchant profile. Sign out and sign in again. If this continues, contact support."
        409 -> "Your profile cannot be submitted in its current status. Refresh your profile or contact support."
        408, 429 -> "The submission timed out or the service is busy. Your details are retained; please try again shortly."
        in 500..599 -> "Our server couldn't process the submission. Your details are retained; please try again shortly."
        else -> "We couldn't submit your profile (server response $status). Your details are retained; please try again."
    }

    fun messageForSaveFailure(failure: Exception): String {
        val message = failure.message.orEmpty().lowercase()
        return when {
            "401" in message || "403" in message || "unauthorized" in message ->
                "Your session may have expired, so we couldn't save your details. Sign in again and retry."
            "404" in message || "merchant_profiles" in message ->
                "We couldn't find your merchant profile to save these details. Please sign in again or contact support."
            "timeout" in message || "connect" in message || "network" in message || "host" in message ->
                "We couldn't connect to save your details. Check your internet connection and try again. Your entries are still here."
            else ->
                "We couldn't save your merchant details. Check your connection and try again. Your entries are still here."
        }
    }

    fun messageForSubmitFailure(failure: Exception): String {
        val message = failure.message.orEmpty().lowercase()
        return when {
            "401" in message || "403" in message || "unauthorized" in message ->
                "Your details were saved, but your session could not submit them for review. Sign in again and retry."
            "404" in message ->
                "Your details were saved, but the submission service or merchant profile wasn't found. Contact support."
            "timeout" in message || "connect" in message || "network" in message || "host" in message ->
                "Your details were saved, but we couldn't reach the submission service. Check your connection and tap Submit for review again."
            else ->
                "Your details were saved, but we couldn't submit them for review. Please retry; you don't need to re-enter anything."
        }
    }
}

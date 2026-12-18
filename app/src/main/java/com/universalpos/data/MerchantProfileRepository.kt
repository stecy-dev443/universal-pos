package com.universalpos.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.filter.eq
import io.github.jan.supabase.postgrest.result.decodeSingleOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MerchantProfile(
    @SerialName("user_id") val userId: String,
    @SerialName("business_name") val businessName: String,
    @SerialName("contact_name") val contactName: String? = null,
    @SerialName("phone_number") val phoneNumber: String? = null,
    @SerialName("country_code") val countryCode: String = "KE",
    @SerialName("default_currency") val defaultCurrency: String = "KES",
    @SerialName("onboarding_status") val onboardingStatus: String
)

class MerchantProfileRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client
) {
    suspend fun fetchOwnProfile(userId: String): MerchantProfile? =
        client.postgrest["merchant_profiles"].select(
            Columns.list(
                "user_id",
                "business_name",
                "contact_name",
                "phone_number",
                "country_code",
                "default_currency",
                "onboarding_status"
            )
        ) {
            filter { eq("user_id", userId) }
        }.decodeSingleOrNull<MerchantProfile>()

    suspend fun updateOwnDetails(
        userId: String,
        businessName: String,
        contactName: String,
        phoneNumber: String
    ) {
        client.postgrest["merchant_profiles"].update({
            this["business_name"] = businessName.trim()
            this["contact_name"] = contactName.trim()
            this["phone_number"] = phoneNumber
        }) {
            filter { eq("user_id", userId) }
        }
    }

    suspend fun submitForReview() {
        val response = client.functions("submit-merchant-onboarding")
        if (response.status.value !in 200..299) {
            val message = when (response.status.value) {
                401 -> "Your session has expired. Sign in again."
                409 -> "This merchant profile cannot be submitted in its current status."
                422 -> "Complete your business name, contact name and Kenyan mobile number."
                else -> "We couldn't submit your profile. Please try again."
            }
            throw IllegalStateException(message)
        }
    }
}

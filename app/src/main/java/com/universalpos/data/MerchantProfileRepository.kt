package com.universalpos.data

import com.universalpos.domain.MerchantOnboardingException
import com.universalpos.domain.MerchantOnboardingFailure
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.CancellationException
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
        try {
            client.postgrest["merchant_profiles"].update({
                this["business_name"] = businessName.trim()
                this["contact_name"] = contactName.trim()
                this["phone_number"] = phoneNumber
            }) {
                filter { eq("user_id", userId) }
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            throw MerchantOnboardingException(
                MerchantOnboardingFailure.messageForSaveFailure(failure)
            )
        }
    }

    suspend fun submitForReview() {
        try {
            val response = client.functions.invoke("submit-merchant-onboarding")
            val status = response.status.value
            if (status !in 200..299) {
                throw MerchantOnboardingException(
                    MerchantOnboardingFailure.messageForHttpStatus(status)
                )
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: MerchantOnboardingException) {
            throw failure
        } catch (failure: Exception) {
            throw MerchantOnboardingException(
                MerchantOnboardingFailure.messageForSubmitFailure(failure)
            )
        }
    }
}

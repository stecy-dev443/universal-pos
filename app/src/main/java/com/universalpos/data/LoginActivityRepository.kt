package com.universalpos.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class ApproximateLoginLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?
)

@Serializable
private data class LoginActivityInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("location_consent") val locationConsent: Boolean,
    @SerialName("latitude") val latitude: Double? = null,
    @SerialName("longitude") val longitude: Double? = null,
    @SerialName("accuracy_meters") val accuracyMeters: Float? = null,
    @SerialName("location_source") val locationSource: String
)

class LoginActivityRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client
) {
    /**
     * Records a successful sign-in. Coordinates are optional and are only supplied
     * when the merchant explicitly opted in and Android granted approximate access.
     * This is device-reported context, not verified proof of physical presence.
     */
    suspend fun recordSuccessfulLogin(location: ApproximateLoginLocation?, locationConsent: Boolean) {
        val userId = client.auth.currentUserOrNull()?.id ?: return
        val hasLocation = location != null
        client.postgrest["merchant_login_activity"].insert(
            LoginActivityInsert(
                userId = userId,
                locationConsent = locationConsent,
                latitude = location?.latitude,
                longitude = location?.longitude,
                accuracyMeters = location?.accuracyMeters,
                locationSource = when { !locationConsent -> "not_shared"; hasLocation -> "android_approximate"; else -> "unavailable" }
            )
        )
    }
}

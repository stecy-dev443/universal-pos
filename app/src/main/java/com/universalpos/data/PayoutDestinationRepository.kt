package com.universalpos.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class PayoutDestination(
    val id: String,
    val provider: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("account_mask") val accountMask: String? = null,
    val currency: String,
    @SerialName("is_default") val isDefault: Boolean,
    val status: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
data class CreatePayoutDestinationRequest(
    @SerialName("account_name") val accountName: String,
    @SerialName("phone_number") val phoneNumber: String
)

@Serializable
data class CreatePayoutDestinationResponse(
    val destination: PayoutDestination,
    @SerialName("already_exists") val alreadyExists: Boolean = false
)

class PayoutDestinationRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = Headers.build {
        append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    }

    suspend fun fetchOwnDestinations(merchantId: String): List<PayoutDestination> =
        client.postgrest["payout_destinations"].select(
            Columns.list(
                "id",
                "provider",
                "display_name",
                "account_mask",
                "currency",
                "is_default",
                "status",
                "created_at"
            )
        ) {
            filter { eq("merchant_id", merchantId) }
            order("created_at", Order.DESCENDING)
            limit(20)
        }.decodeList<PayoutDestination>()

    suspend fun addMpesaDestination(
        accountName: String,
        phoneNumber: String
    ): CreatePayoutDestinationResponse {
        val response = client.functions(
            "create-payout-destination",
            CreatePayoutDestinationRequest(accountName, phoneNumber),
            headers = jsonHeaders
        )
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val providerMessage = runCatching {
                json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content
            }.getOrNull()
            throw IllegalStateException(providerMessage ?: "Payout destination could not be saved. Try again.")
        }
        return json.decodeFromString(body)
    }
}

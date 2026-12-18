package com.universalpos.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.parseToJsonElement

@Serializable
data class InitializePaymentRequest(
    @SerialName("item_description") val itemDescription: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("customer_email") val customerEmail: String
)

@Serializable
data class InitializePaymentResponse(
    @SerialName("authorization_url") val authorizationUrl: String,
    val reference: String,
    @SerialName("transaction_id") val transactionId: String,
    @SerialName("receipt_reference") val receiptReference: String
)

@Serializable
data class VerifyPaymentRequest(val reference: String)

@Serializable
data class VerifyPaymentResponse(
    val status: String,
    val reference: String,
    @SerialName("receipt_reference") val receiptReference: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val currency: String,
    @SerialName("payment_method") val paymentMethod: String? = null
)

class PaymentRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = Headers.build {
        append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    }

    suspend fun initializePayment(
        itemDescription: String,
        amountMinor: Long,
        customerEmail: String
    ): InitializePaymentResponse {
        val response = client.functions(
            "initialize-pos-payment",
            InitializePaymentRequest(itemDescription, amountMinor, customerEmail),
            headers = jsonHeaders
        )
        return json.decodeFromString(response.bodyAsText())
    }

    suspend fun verifyPayment(reference: String): VerifyPaymentResponse {
        val response = client.functions(
            "verify-pos-payment",
            VerifyPaymentRequest(reference),
            headers = jsonHeaders
        )
        return json.decodeFromString(response.bodyAsText())
    }
}

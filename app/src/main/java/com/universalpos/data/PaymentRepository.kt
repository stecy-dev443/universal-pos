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

@Serializable
data class InitializePaymentRequest(
    @SerialName("item_description") val itemDescription: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("customer_email") val customerEmail: String,
    @SerialName("customer_name") val customerName: String,
    @SerialName("transaction_location") val transactionLocation: String
)

@Serializable
data class InitializePaymentResponse(
    @SerialName("authorization_url") val authorizationUrl: String,
    val reference: String,
    @SerialName("transaction_id") val transactionId: String,
    @SerialName("receipt_reference") val receiptReference: String
)

@Serializable
data class InitializeMpesaPaymentRequest(
    @SerialName("item_description") val itemDescription: String,
    @SerialName("amount_minor") val amountMinor: Long,
    @SerialName("customer_name") val customerName: String,
    @SerialName("customer_phone") val customerPhone: String,
    @SerialName("transaction_location") val transactionLocation: String
)

@Serializable
data class InitializeMpesaPaymentResponse(
    val reference: String,
    @SerialName("transaction_id") val transactionId: String,
    @SerialName("receipt_reference") val receiptReference: String,
    @SerialName("customer_message") val customerMessage: String? = null
)

@Serializable
data class VerifyPaymentRequest(val reference: String)

@Serializable
data class VerifyPaymentResponse(
    val status: String,
    val reference: String,
    @SerialName("receipt_reference") val receiptReference: String,
    @SerialName("item_description") val itemDescription: String,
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
        customerEmail: String,
        customerName: String,
        transactionLocation: String
    ): InitializePaymentResponse {
        val response = client.functions(
            "initialize-pos-payment",
            InitializePaymentRequest(itemDescription, amountMinor, customerEmail, customerName, transactionLocation),
            headers = jsonHeaders
        )
        return json.decodeFromString(response.bodyAsText())
    }

    suspend fun initializeMpesaPayment(
        itemDescription: String,
        amountMinor: Long,
        customerName: String,
        customerPhone: String,
        transactionLocation: String
    ): InitializeMpesaPaymentResponse {
        val response = client.functions(
            "initialize-mpesa-payment",
            InitializeMpesaPaymentRequest(
                itemDescription, amountMinor, customerName, customerPhone, transactionLocation
            ),
            headers = jsonHeaders
        )
        return json.decodeFromString(response.bodyAsText())
    }

    suspend fun verifyPayment(reference: String): VerifyPaymentResponse {
        val functionName = if (reference.startsWith("MPESA-")) "verify-mpesa-payment" else "verify-pos-payment"
        val response = client.functions(
            functionName,
            VerifyPaymentRequest(reference),
            headers = jsonHeaders
        )
        return json.decodeFromString(response.bodyAsText())
    }
}

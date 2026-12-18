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
data class PaymentTransaction(
    val id: String,
    @SerialName("item_description") val itemDescription: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val currency: String,
    @SerialName("payment_method") val paymentMethod: String,
    val provider: String? = null,
    val status: String,
    @SerialName("payout_status") val payoutStatus: String,
    @SerialName("receipt_reference") val receiptReference: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("authorized_at") val authorizedAt: String? = null,
    @SerialName("settled_at") val settledAt: String? = null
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
        customerEmail: String
    ): InitializePaymentResponse {
        val response = client.functions(
            "initialize-pos-payment",
            InitializePaymentRequest(itemDescription, amountMinor, customerEmail),
            headers = jsonHeaders
        )
        return json.decodeFromString(response.bodyAsText())
    }

    suspend fun fetchRecentTransactions(merchantId: String): List<PaymentTransaction> =
        client.postgrest["payment_transactions"].select(
            Columns.list(
                "id",
                "item_description",
                "amount_minor",
                "currency",
                "payment_method",
                "provider",
                "status",
                "payout_status",
                "receipt_reference",
                "created_at",
                "authorized_at",
                "settled_at"
            )
        ) {
            filter { eq("merchant_id", merchantId) }
            order("created_at", Order.DESCENDING)
            limit(50)
        }.decodeList<PaymentTransaction>()

    suspend fun verifyPayment(reference: String): VerifyPaymentResponse {
        val response = client.functions(
            "verify-pos-payment",
            VerifyPaymentRequest(reference),
            headers = jsonHeaders
        )
        return json.decodeFromString(response.bodyAsText())
    }
}

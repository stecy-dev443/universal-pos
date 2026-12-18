package com.universalpos.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PaymentTransaction(
    val id: String,
    @SerialName("item_description") val itemDescription: String,
    @SerialName("amount_minor") val amountMinor: Long,
    val currency: String,
    val status: String,
    @SerialName("payout_status") val payoutStatus: String,
    @SerialName("payment_method") val paymentMethod: String,
    @SerialName("provider_channel") val providerChannel: String? = null,
    @SerialName("receipt_reference") val receiptReference: String,
    @SerialName("provider_transaction_ref") val providerReference: String? = null,
    @SerialName("customer_name") val customerName: String? = null,
    @SerialName("customer_phone") val customerPhone: String? = null,
    @SerialName("transaction_location") val transactionLocation: String? = null,
    @SerialName("created_at") val createdAt: String
)

class TransactionRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client
) {
    suspend fun fetchRecentTransactions(merchantId: String, limit: Long = 30): List<PaymentTransaction> =
        client.postgrest["payment_transactions"].select(
            Columns.list(
                "id",
                "item_description",
                "amount_minor",
                "currency",
                "status",
                "payout_status",
                "payment_method",
                "provider_channel",
                "receipt_reference",
                "provider_transaction_ref",
                "customer_name",
                "customer_phone",
                "transaction_location",
                "created_at"
            )
        ) {
            filter { eq("merchant_id", merchantId) }
            order("created_at", Order.DESCENDING)
            limit(limit)
        }.decodeList<PaymentTransaction>()
}

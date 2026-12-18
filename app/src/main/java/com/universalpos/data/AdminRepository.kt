package com.universalpos.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AdminRepository(private val client: SupabaseClient = SupabaseClientProvider.client) {
    suspend fun isAdmin(): Boolean =
        client.postgrest.rpc("is_universal_pos_admin").decodeSingle<Boolean>()

    suspend fun pendingMerchants(): List<MerchantProfile> =
        client.postgrest["merchant_profiles"].select(
            Columns.list("user_id", "business_name", "contact_name", "phone_number",
                "country_code", "default_currency", "onboarding_status")
        ) {
            filter { eq("onboarding_status", "pending_review") }
            order("created_at", Order.ASCENDING)
        }.decodeList<MerchantProfile>()

    suspend fun allTransactions(): List<PaymentTransaction> =
        client.postgrest["payment_transactions"].select(
            Columns.list("id", "item_description", "amount_minor", "currency",
                "status", "payout_status", "payment_method", "provider_channel",
                "receipt_reference", "provider_transaction_ref", "created_at")
        ) {
            order("created_at", Order.DESCENDING)
            limit(100)
        }.decodeList<PaymentTransaction>()

    suspend fun reviewMerchant(userId: String, decision: String, reason: String = "") {
        val params = buildJsonObject {
            put("p_merchant_user_id", userId)
            put("p_decision", decision)
            put("p_reason", reason)
        }
        client.postgrest.rpc("admin_review_merchant", params)
    }
}

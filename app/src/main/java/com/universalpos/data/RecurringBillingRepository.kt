package com.universalpos.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class RecurringBillingRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonHeaders = Headers.build {
        append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    }

    suspend fun manage(payload: JsonObject): JsonObject {
        val response = client.functions(
            "manage-recurring-billing",
            payload,
            headers = jsonHeaders
        )
        val parsed = json.parseToJsonElement(response.bodyAsText())
        return parsed as? JsonObject ?: error("Unexpected recurring billing response.")
    }

    suspend fun createCheckout(payload: JsonObject): JsonObject {
        val response = client.functions(
            "create-recurring-checkout",
            payload,
            headers = jsonHeaders
        )
        val parsed = json.parseToJsonElement(response.bodyAsText())
        return parsed as? JsonObject ?: error("Unexpected recurring checkout response.")
    }

    suspend fun dashboard(): JsonObject = manage(
        kotlinx.serialization.json.buildJsonObject { put("action", "dashboard") }
    )
}

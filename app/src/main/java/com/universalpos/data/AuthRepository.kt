package com.universalpos.data

import com.universalpos.domain.ValidatedMerchantSignup
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface AuthResult {
    data object Authenticated : AuthResult
    data object EmailConfirmationRequired : AuthResult
    data class Failed(val message: String) : AuthResult
}

class AuthRepository(
    private val client: SupabaseClient = SupabaseClientProvider.client
) {
    val sessionStatus = client.auth.sessionStatus

    suspend fun signUp(input: ValidatedMerchantSignup): AuthResult = try {
        val user = client.auth.signUpWith(Email) {
            email = input.email
            password = input.password
            data = buildJsonObject {
                put("business_name", input.businessName)
                put("contact_name", input.contactName)
                put("phone_number", input.phoneNumber)
                put("country_code", "KE")
                put("default_currency", "KES")
            }
        }
        if (user == null) AuthResult.Authenticated else AuthResult.EmailConfirmationRequired
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AuthResult.Failed(messageFor(error.message))
    }

    suspend fun signIn(
        email: String,
        password: String,
        locationConsent: Boolean = false,
        locationProvider: (() -> ApproximateLoginLocation?)? = null
    ): AuthResult = try {
        client.auth.signInWith(Email) {
            this.email = email.trim().lowercase()
            this.password = password
        }
        // Auth state changes immediately after sign-in; keep the best-effort audit write
        // independent from the login screen's lifecycle so navigation cannot cancel it.
        withContext(NonCancellable) {
            try {
                val location = if (locationConsent) locationProvider?.invoke() else null
                LoginActivityRepository(client).recordSuccessfulLogin(location, locationConsent)
            } catch (_: Exception) {
                // Login must succeed even if the optional activity log is unavailable.
            }
        }
        AuthResult.Authenticated
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AuthResult.Failed(messageFor(error.message))
    }

    suspend fun signOut() {
        client.auth.signOut()
    }

    private fun messageFor(rawMessage: String?): String {
        val message = rawMessage.orEmpty().lowercase()
        return when {
            "invalid login credentials" in message -> "Email or password is incorrect."
            "email not confirmed" in message -> "Verify your email before signing in."
            "already registered" in message -> "An account with this email already exists."
            "password" in message && ("weak" in message || "short" in message) ->
                "Choose a stronger password and try again."
            else -> "Authentication failed. Check your details and connection, then try again."
        }
    }
}

package com.universalpos.ui

import com.universalpos.data.AuthRepository
import com.universalpos.data.MerchantProfileRepository
import com.universalpos.data.SupabaseClientProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch

@Composable
fun UniversalPosApp() {
    val authRepository = remember { AuthRepository(SupabaseClientProvider.client) }
    val profileRepository = remember { MerchantProfileRepository(SupabaseClientProvider.client) }
    val sessionStatus by authRepository.sessionStatus.collectAsState()
    val scope = rememberCoroutineScope()

    when (val status = sessionStatus) {
        is SessionStatus.Authenticated -> {
            val userId = status.session.user?.id
            if (userId == null) {
                MerchantStatusScreen(
                    title = "Session unavailable",
                    message = "We couldn't identify your merchant account. Sign out and sign in again.",
                    onSignOut = { scope.launch { authRepository.signOut() } }
                )
            } else {
                MerchantGate(
                    userId = userId,
                    profileRepository = profileRepository,
                    onSignOut = { scope.launch { authRepository.signOut() } }
                )
            }
        }
        SessionStatus.Initializing -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Text("Loading secure merchant session.")
            }
        }
        is SessionStatus.NotAuthenticated, is SessionStatus.RefreshFailure -> {
            AuthScreen(authRepository = authRepository)
        }
    }
}

@Composable
private fun MerchantGate(
    userId: String,
    profileRepository: MerchantProfileRepository,
    onSignOut: () -> Unit
) {
    var profile by remember(userId) { mutableStateOf<com.universalpos.data.MerchantProfile?>(null) }
    var isLoading by remember(userId) { mutableStateOf(true) }
    var hasError by remember(userId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun refreshProfile() {
        scope.launch {
            isLoading = true
            hasError = false
            try {
                profile = profileRepository.fetchOwnProfile(userId)
            } catch (_: Exception) {
                hasError = true
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(userId) {
        try {
            profile = profileRepository.fetchOwnProfile(userId)
        } catch (_: Exception) {
            hasError = true
        } finally {
            isLoading = false
        }
    }

    when {
        isLoading -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Text("Loading merchant profile.")
            }
        }
        hasError -> MerchantStatusScreen(
            title = "Profile unavailable",
            message = "We couldn't load your merchant profile. Check your connection, then retry.",
            onSignOut = onSignOut,
            onRetry = { refreshProfile() }
        )
        profile == null -> MerchantStatusScreen(
            title = "Profile not found",
            message = "Your account exists, but its merchant profile could not be found. Contact support before accepting payments.",
            onSignOut = onSignOut,
            onRetry = { refreshProfile() }
        )
        else -> when (profile!!.onboardingStatus) {
            "incomplete" -> MerchantOnboardingScreen(
                profile = profile!!,
                repository = profileRepository,
                onSubmitted = { refreshProfile() },
                onSignOut = onSignOut
            )
            "pending_review" -> MerchantStatusScreen(
                title = "Profile under review",
                message = "Your merchant details have been submitted. Live payment tools unlock after approval.",
                onSignOut = onSignOut
            )
            "approved" -> PosHome(onSignOut = onSignOut)
            "suspended" -> MerchantStatusScreen(
                title = "Merchant account suspended",
                message = "Payment tools are unavailable. Contact support for assistance.",
                onSignOut = onSignOut
            )
            else -> MerchantStatusScreen(
                title = "Account status unavailable",
                message = "Your merchant profile has an unrecognized status. Contact support.",
                onSignOut = onSignOut
            )
        }
    }
}

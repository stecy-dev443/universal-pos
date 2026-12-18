package com.universalpos.ui

import com.universalpos.data.AuthRepository
import com.universalpos.data.SupabaseClientProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch

@Composable
fun UniversalPosApp() {
    val authRepository = remember { AuthRepository(SupabaseClientProvider.client) }
    val sessionStatus by authRepository.sessionStatus.collectAsState()
    val scope = rememberCoroutineScope()

    when (sessionStatus) {
        is SessionStatus.Authenticated -> {
            PosHome(
                onSignOut = {
                    scope.launch { authRepository.signOut() }
                }
            )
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
        SessionStatus.NotAuthenticated -> {
            AuthScreen(
                authRepository = authRepository,
                onAuthenticated = { }
            )
        }
    }
}

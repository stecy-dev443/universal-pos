package com.universalpos

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.universalpos.data.SupabaseClientProvider
import com.universalpos.ui.PaymentDeepLinkEvents
import com.universalpos.ui.UniversalPosApp
import io.github.jan.supabase.auth.handleDeeplinks

private val Ink = Color(0xFF182A2A)
private val Canvas = Color(0xFFF4F7F5)
private val Green = Color(0xFF176B5B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.data?.host == "auth-callback") SupabaseClientProvider.client.handleDeeplinks(intent)
        handlePaymentReturn(intent)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Green,
                    onPrimary = Color.White,
                    background = Canvas,
                    surface = Color.White,
                    onSurface = Ink
                )
            ) {
                UniversalPosApp()
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.data?.host == "auth-callback") SupabaseClientProvider.client.handleDeeplinks(intent)
        handlePaymentReturn(intent)
    }

    private fun handlePaymentReturn(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "universalpos" || uri.host != "payment-result") return
        val reference = uri.getQueryParameter("reference") ?: return
        if (reference.matches(Regex("^UP-[0-9a-fA-F-]{36}$"))) {
            PaymentDeepLinkEvents.emit(reference)
        }
    }
}

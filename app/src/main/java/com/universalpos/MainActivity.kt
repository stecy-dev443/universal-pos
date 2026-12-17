package com.universalpos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.launch

private val Ink = Color(0xFF182A2A)
private val Muted = Color(0xFF687777)
private val Canvas = Color(0xFFF4F7F5)
private val Green = Color(0xFF176B5B)
private val PaleGreen = Color(0xFFE3F0EA)

private val supabase by lazy {
    createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    ) {
        install(Auth)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
}

private enum class AuthMode { LOGIN, REGISTER, RESET }

@Composable
private fun UniversalPosApp() {
    val scope = rememberCoroutineScope()
    var authenticated by remember { mutableStateOf(false) }
    var checkingSession by remember { mutableStateOf(true) }
    var configured by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        configured = BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()
        if (configured) {
            authenticated = runCatching {
                supabase.auth.awaitInitialization()
                supabase.auth.currentSessionOrNull() != null
            }.getOrDefault(false)
        }
        checkingSession = false
    }

    when {
        checkingSession -> Box(Modifier.fillMaxSize().background(Canvas), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Green)
        }
        !configured -> ConfigurationNotice()
        authenticated -> MerchantHome(onSignOut = {
            scope.launch {
                runCatching { supabase.auth.signOut() }
                authenticated = false
            }
        })
        else -> AuthScreen(onAuthenticated = { authenticated = true })
    }
}

@Composable
private fun ConfigurationNotice() {
    Surface(Modifier.fillMaxSize(), color = Canvas) {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text("UNIVERSAL POS", color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Text("One secure place to run your sales.", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("The app is connected to the correct Supabase project URL, but its publishable key has not been added yet.", color = Muted)
            Spacer(Modifier.height(16.dp))
            Text("Add SUPABASE_PUBLISHABLE_KEY to your local.properties file, then sync and run again. Use the publishable/anon key only — never a service-role or secret key.", color = Ink)
        }
    }
}

@Composable
private fun AuthScreen(onAuthenticated: () -> Unit) {
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var business by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val title = when (mode) {
        AuthMode.LOGIN -> "Welcome back."
        AuthMode.REGISTER -> "Set up your business."
        AuthMode.RESET -> "Reset your password."
    }
    val subtitle = when (mode) {
        AuthMode.LOGIN -> "Sign in to manage your collections."
        AuthMode.REGISTER -> "Create your merchant account in a few steps."
        AuthMode.RESET -> "We'll send a password reset link to your email."
    }

    Surface(Modifier.fillMaxSize(), color = Canvas) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("UNIVERSAL POS", color = Green, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Text(title, color = Ink, fontSize = 29.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 14.sp)

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (mode == AuthMode.REGISTER) {
                        OutlinedTextField(business, { business = it; message = null }, Modifier.fillMaxWidth(), label = { Text("Business name") }, singleLine = true)
                        OutlinedTextField(contact, { contact = it; message = null }, Modifier.fillMaxWidth(), label = { Text("Your full name") }, singleLine = true)
                        OutlinedTextField(phone, { phone = it; message = null }, Modifier.fillMaxWidth(), label = { Text("Phone number") }, placeholder = { Text("07XX XXX XXX") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    }
                    OutlinedTextField(email, { email = it.trim(); message = null }, Modifier.fillMaxWidth(), label = { Text("Email address") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true)
                    if (mode != AuthMode.RESET) {
                        OutlinedTextField(password, { password = it; message = null }, Modifier.fillMaxWidth(), label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    }

                    Button(
                        onClick = {
                            busy = true
                            message = null
                            isError = false
                            scope.launch {
                                try {
                                    when (mode) {
                                        AuthMode.REGISTER -> {
                                            require(business.isNotBlank()) { "Enter your business name." }
                                            require(contact.isNotBlank()) { "Enter your full name." }
                                            require(phone.isNotBlank()) { "Enter your phone number." }
                                            require(email.contains("@")) { "Enter a valid email address." }
                                            require(password.length >= 8) { "Use a password with at least 8 characters." }
                                            supabase.auth.signUpWith(Email) {
                                                this.email = email
                                                this.password = password
                                                data = buildJsonObject {
                                                    put("business_name", business.trim())
                                                    put("contact_name", contact.trim())
                                                    put("phone_number", phone.trim())
                                                    put("country_code", "KE")
                                                }
                                            }
                                            message = "Account created. Check your email for the verification link, then return here and sign in."
                                        }
                                        AuthMode.LOGIN -> {
                                            require(email.contains("@")) { "Enter a valid email address." }
                                            require(password.isNotBlank()) { "Enter your password." }
                                            supabase.auth.signInWith(Email) {
                                                this.email = email
                                                this.password = password
                                            }
                                            onAuthenticated()
                                        }
                                        AuthMode.RESET -> {
                                            require(email.contains("@")) { "Enter a valid email address." }
                                            supabase.auth.resetPasswordForEmail(email)
                                            message = "If that email is registered, a password reset link is on its way."
                                        }
                                    }
                                } catch (e: Exception) {
                                    isError = true
                                    message = e.message?.take(180) ?: "Something went wrong. Please try again."
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Green)
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text(when (mode) {
                            AuthMode.LOGIN -> "Sign in"
                            AuthMode.REGISTER -> "Create merchant account"
                            AuthMode.RESET -> "Send reset link"
                        }, fontWeight = FontWeight.Bold)
                    }

                    if (message != null) {
                        Text(message!!, color = if (isError) Color(0xFFB3261E) else Green, fontSize = 12.sp)
                    }
                }
            }

            when (mode) {
                AuthMode.LOGIN -> {
                    TextButton(onClick = { mode = AuthMode.RESET; message = null }, modifier = Modifier.align(Alignment.End)) { Text("Forgot password?") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text("New to Universal POS? ", color = Muted)
                        TextButton(onClick = { mode = AuthMode.REGISTER; message = null }) { Text("Create account") }
                    }
                }
                AuthMode.REGISTER -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Text("Already registered? ", color = Muted)
                    TextButton(onClick = { mode = AuthMode.LOGIN; message = null }) { Text("Sign in") }
                }
                AuthMode.RESET -> TextButton(onClick = { mode = AuthMode.LOGIN; message = null }) { Text("Back to sign in") }
            }
            Text("Your password is handled by Supabase Auth. Universal POS never sees or stores card PINs, CVVs or full card numbers.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun MerchantHome(onSignOut: () -> Unit) {
    var item by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }

    Surface(Modifier.fillMaxSize(), color = Canvas) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("UNIVERSAL POS", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Good business starts here.", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onSignOut) { Text("Sign out") }
            }
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
                Column(Modifier.padding(20.dp)) {
                    Text("TODAY'S COLLECTIONS", color = Color(0xFFB7C9C2), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text("KES 0.00", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text("Confirmed transactions will appear here.", color = Color(0xFFD3DFDA), fontSize = 12.sp)
                }
            }
            Text("Request a payment", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(item, { item = it; notice = null }, Modifier.fillMaxWidth(), label = { Text("Item purchased") }, placeholder = { Text("e.g. Blue shirt") }, singleLine = true)
                    OutlinedTextField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' }; notice = null }, Modifier.fillMaxWidth(), label = { Text("Amount (KES)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    Button(onClick = {
                        notice = if (item.isBlank() || (amount.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) <= java.math.BigDecimal.ZERO)
                            "Enter an item and a valid amount."
                        else "Payment setup is not connected yet. No payment has been requested or charged."
                    }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                        Text("Continue to payment setup", fontWeight = FontWeight.Bold)
                    }
                    if (notice != null) Text(notice!!, color = Muted, fontSize = 12.sp)
                }
            }
            Text("Recent activity  ·  No transactions yet", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text("SECURE BY DESIGN  ·  PAYMENT PROVIDER NOT CONNECTED", Modifier.fillMaxWidth().background(PaleGreen, RoundedCornerShape(10.dp)).padding(12.dp), color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

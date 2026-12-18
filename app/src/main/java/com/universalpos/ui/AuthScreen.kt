package com.universalpos.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

import com.universalpos.data.AuthRepository
import com.universalpos.data.ApproximateLocationProvider
import com.universalpos.data.LoginActivityRepository
import com.universalpos.data.AuthResult
import com.universalpos.domain.MerchantSignupError
import com.universalpos.domain.MerchantSignupInput
import com.universalpos.domain.MerchantSignupValidation
import com.universalpos.domain.MerchantSignupValidator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val AuthInk = Color(0xFF182A2A)
private val AuthMuted = Color(0xFF687777)
private val AuthCanvas = Color(0xFFF4F7F5)
private val AuthGreen = Color(0xFF176B5B)

private enum class AuthMode { SIGN_IN, SIGN_UP }

@Composable
fun AuthScreen(
    authRepository: AuthRepository
) {
    var mode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var businessName by remember { mutableStateOf("") }
    var contactName by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var shareLoginLocation by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val loginActivityRepository = remember { LoginActivityRepository() }

    fun completeSignIn(includeLocation: Boolean) {
        scope.launch {
            isLoading = true
            when (val result = authRepository.signIn(email, password)) {
                AuthResult.Authenticated -> {
                    // Location recording is best-effort and must never block a valid sign-in.
                    try {
                        val location = if (includeLocation) {
                            ApproximateLocationProvider.read(context)
                        } else null
                        loginActivityRepository.recordSuccessfulLogin(location, includeLocation)
                    } catch (_: Exception) {
                        // Authentication has succeeded; silently preserve access if audit logging is unavailable.
                    }
                }
                AuthResult.EmailConfirmationRequired ->
                    successMessage = "Check your email to confirm your account."
                is AuthResult.Failed -> errorMessage = result.message
            }
            isLoading = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        completeSignIn(includeLocation = granted)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = AuthCanvas) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("UNIVERSAL POS", color = AuthGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                if (mode == AuthMode.SIGN_IN) "Welcome back." else "Set up your business.",
                color = AuthInk,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (mode == AuthMode.SIGN_IN) "Sign in to your merchant account." else "Create a secure merchant account to get started.",
                color = AuthMuted,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(22.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (mode == AuthMode.SIGN_UP) {
                        OutlinedTextField(
                            value = businessName,
                            onValueChange = { businessName = it; errorMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Business name") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = contactName,
                            onValueChange = { contactName = it; errorMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Your full name") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = phoneNumber,
                            onValueChange = { phoneNumber = it; errorMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Kenyan mobile number") },
                            placeholder = { Text("07... or 01...") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; errorMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email address") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; errorMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true
                    )
                    if (mode == AuthMode.SIGN_UP) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; errorMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Confirm password") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true
                        )
                        Text("Use at least 12 characters. Live payments remain locked until your merchant profile is approved.", color = AuthMuted, fontSize = 11.sp)
                    }

                    if (mode == AuthMode.SIGN_IN) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = shareLoginLocation,
                                onCheckedChange = { shareLoginLocation = it },
                                enabled = !isLoading
                            )
                            Text(
                                "Include approximate location with this sign-in (optional)",
                                color = AuthMuted,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            "Only a coarse device location is recorded when available. You can sign in without sharing it.",
                            color = AuthMuted,
                            fontSize = 11.sp
                        )
                    }

                    if (errorMessage != null) {
                        Text(errorMessage!!, color = Color(0xFFB3261E), fontSize = 12.sp)
                    }
                    if (successMessage != null) {
                        Text(successMessage!!, color = AuthGreen, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            errorMessage = null
                            successMessage = null
                            if (mode == AuthMode.SIGN_IN) {
                                val permissionGranted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                if (shareLoginLocation && !permissionGranted) {
                                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                } else {
                                    completeSignIn(includeLocation = shareLoginLocation && permissionGranted)
                                }
                            } else {
                                when (val validation = MerchantSignupValidator.validate(
                                    MerchantSignupInput(
                                        businessName = businessName,
                                        contactName = contactName,
                                        email = email,
                                        phoneNumber = phoneNumber,
                                        password = password,
                                        confirmPassword = confirmPassword
                                    )
                                )) {
                                    is MerchantSignupValidation.Invalid -> {
                                        errorMessage = validation.error.toUserMessage()
                                    }
                                    is MerchantSignupValidation.Valid -> {
                                        scope.launch {
                                            isLoading = true
                                            when (val result = authRepository.signUp(validation.value)) {
                                                AuthResult.Authenticated -> Unit
                                                AuthResult.EmailConfirmationRequired -> {
                                                    mode = AuthMode.SIGN_IN
                                                    successMessage = "Account created. Check your email to confirm, then sign in."
                                                }
                                                is AuthResult.Failed -> errorMessage = result.message
                                            }
                                            isLoading = false
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AuthGreen)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text(if (mode == AuthMode.SIGN_IN) "Sign in" else "Create merchant account", fontWeight = FontWeight.Bold)
                        }
                    }

                    TextButton(
                        onClick = {
                            mode = if (mode == AuthMode.SIGN_IN) AuthMode.SIGN_UP else AuthMode.SIGN_IN
                            errorMessage = null
                            successMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (mode == AuthMode.SIGN_IN) "New to Universal POS? Create an account" else "Already registered? Sign in",
                            color = AuthGreen
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Payments remain disabled until merchant verification is complete.", color = AuthMuted, fontSize = 11.sp)
        }
    }
}

private fun MerchantSignupError.toUserMessage(): String = when (this) {
    MerchantSignupError.BUSINESS_NAME_REQUIRED -> "Enter your business name."
    MerchantSignupError.BUSINESS_NAME_TOO_LONG -> "Business name must be 80 characters or fewer."
    MerchantSignupError.CONTACT_NAME_REQUIRED -> "Enter your full name."
    MerchantSignupError.CONTACT_NAME_TOO_LONG -> "Your name must be 80 characters or fewer."
    MerchantSignupError.INVALID_EMAIL -> "Enter a valid email address."
    MerchantSignupError.INVALID_KENYAN_PHONE -> "Enter a Kenyan mobile number starting with 07, 01 or +254."
    MerchantSignupError.PASSWORD_TOO_SHORT -> "Password must contain at least 12 characters."
    MerchantSignupError.PASSWORD_TOO_LONG -> "Password must be 128 characters or fewer."
    MerchantSignupError.PASSWORD_MISMATCH -> "The passwords do not match."
}

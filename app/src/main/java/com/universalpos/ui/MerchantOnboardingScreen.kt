package com.universalpos.ui

import com.universalpos.data.MerchantProfile
import com.universalpos.data.MerchantProfileRepository
import com.universalpos.domain.MerchantOnboardingException
import com.universalpos.domain.MerchantSignupValidator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val OnboardingCanvas = Color(0xFFF4F7F5)
private val OnboardingInk = Color(0xFF182A2A)
private val OnboardingMuted = Color(0xFF687777)
private val OnboardingGreen = Color(0xFF176B5B)

@Composable
fun MerchantOnboardingScreen(
    profile: MerchantProfile,
    repository: MerchantProfileRepository,
    onSubmitted: () -> Unit,
    onSignOut: () -> Unit
) {
    var businessName by remember(profile.userId) { mutableStateOf(profile.businessName) }
    var contactName by remember(profile.userId) { mutableStateOf(profile.contactName.orEmpty()) }
    var phoneNumber by remember(profile.userId) { mutableStateOf(profile.phoneNumber.orEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Surface(modifier = Modifier.fillMaxSize(), color = OnboardingCanvas) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onSignOut, enabled = !isLoading) {
                    Text("Sign out", color = OnboardingGreen)
                }
            }
            Text("MERCHANT SETUP", color = OnboardingGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Complete your business profile.", color = OnboardingInk, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Your details are reviewed before live payment tools are enabled.",
                color = OnboardingMuted,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(20.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = businessName,
                        onValueChange = { businessName = it; errorMessage = null; successMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Business name") },
                        singleLine = true,
                        enabled = !isLoading
                    )
                    OutlinedTextField(
                        value = contactName,
                        onValueChange = { contactName = it; errorMessage = null; successMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Contact person's full name") },
                        singleLine = true,
                        enabled = !isLoading
                    )
                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it; errorMessage = null; successMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Kenyan mobile number") },
                        placeholder = { Text("07... or +254...") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        enabled = !isLoading
                    )
                    Text("Country: Kenya   ·   Settlement currency: KES", color = OnboardingMuted, fontSize = 12.sp)

                    errorMessage?.let {
                        Text(it, color = Color(0xFFB3261E), fontSize = 12.sp)
                    }
                    successMessage?.let {
                        Text(it, color = OnboardingGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            errorMessage = null
                            successMessage = null
                            val normalizedPhone = MerchantSignupValidator.normalizeKenyanPhone(phoneNumber)
                            when {
                                businessName.trim().length !in 2..80 ->
                                    errorMessage = "Business name must be between 2 and 80 characters."
                                contactName.trim().length !in 2..80 ->
                                    errorMessage = "Contact name must be between 2 and 80 characters."
                                normalizedPhone == null ->
                                    errorMessage = "Enter a Kenyan mobile number starting with 07, 01 or +254."
                                else -> scope.launch {
                                    isLoading = true
                                    try {
                                        repository.updateOwnDetails(
                                            userId = profile.userId,
                                            businessName = businessName.trim(),
                                            contactName = contactName.trim(),
                                            phoneNumber = normalizedPhone
                                        )
                                        repository.submitForReview()
                                        successMessage = "Your profile has been submitted for review."
                                        delay(900)
                                        onSubmitted()
                                    } catch (failure: MerchantOnboardingException) {
                                        errorMessage = failure.userMessage
                                    } catch (_: Exception) {
                                        // Keep the form values and never expose raw SDK/backend exceptions.
                                        errorMessage = "We couldn't save or submit your details. Check your connection and try again. Your entries are still here."
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OnboardingGreen)
                    ) {
                        if (isLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.padding(horizontal = 6.dp))
                                Text("Submitting…", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("Submit for review", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (errorMessage != null && !isLoading) {
                        Text(
                            "You can correct any details above and try again.",
                            color = OnboardingMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MerchantStatusScreen(
    title: String,
    message: String,
    onSignOut: () -> Unit,
    onRetry: (() -> Unit)? = null
) {
    Surface(modifier = Modifier.fillMaxSize(), color = OnboardingCanvas) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("UNIVERSAL POS", color = OnboardingGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(title, color = OnboardingInk, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(message, color = OnboardingMuted, fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = OnboardingGreen)
                ) {
                    Text("Try again")
                }
                Spacer(Modifier.height(8.dp))
            }
            TextButton(onClick = onSignOut) {
                Text("Sign out", color = OnboardingGreen)
            }
        }
    }
}

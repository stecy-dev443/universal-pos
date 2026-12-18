package com.universalpos.ui

import com.universalpos.data.PayoutDestination
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PayoutDestinationSection(
    destinations: List<PayoutDestination>,
    isLoading: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    successMessage: String?,
    onRefresh: () -> Unit,
    onAddMpesa: (String, String) -> Unit
) {
    var accountName by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Payout destination", color = Color(0xFF182A2A), fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("Add the M-Pesa number that belongs to your business.", color = Color(0xFF687777), fontSize = 12.sp)
        }
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = accountName, onValueChange = { accountName = it; validationMessage = null }, modifier = Modifier.fillMaxWidth(), label = { Text("M-Pesa account holder") }, singleLine = true, enabled = !isSaving)
                OutlinedTextField(value = phoneNumber, onValueChange = { phoneNumber = it.filter { ch -> ch.isDigit() || ch == '+' }; validationMessage = null }, modifier = Modifier.fillMaxWidth(), label = { Text("M-Pesa phone number") }, placeholder = { Text("0712345678 or +254712345678") }, singleLine = true, enabled = !isSaving, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                Text("Your number is sent securely to the Universal POS server and forwarded to Paystack to register the recipient. The Paystack recipient token stays on the server; the app displays only a masked number.", color = Color(0xFF687777), fontSize = 10.sp)
                Button(onClick = {
                    val compact = phoneNumber.replace(" ", "").replace("-", "")
                    val validPhone = Regex("^(?:\\+254|0)[17]\\d{8}$").matches(compact)
                    validationMessage = when {
                        accountName.trim().length !in 2..80 -> "Enter the registered account holder's name."
                        !validPhone -> "Enter a valid Kenyan mobile number."
                        else -> null
                    }
                    if (validationMessage == null) onAddMpesa(accountName.trim(), compact)
                }, modifier = Modifier.fillMaxWidth(), enabled = !isSaving, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF176B5B))) {
                    if (isSaving) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp) else Text("Add M-Pesa destination")
                }
                if (validationMessage != null) Text(validationMessage!!, color = Color(0xFFB3261E), fontSize = 11.sp)
                if (errorMessage != null) Text(errorMessage, color = Color(0xFFB3261E), fontSize = 11.sp)
                if (successMessage != null) Text(successMessage, color = Color(0xFF176B5B), fontSize = 11.sp)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Saved destinations", color = Color(0xFF182A2A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            androidx.compose.material3.TextButton(onClick = onRefresh, enabled = !isLoading) { Text("Refresh", color = Color(0xFF176B5B)) }
        }
        when {
            isLoading -> CircularProgressIndicator(color = Color(0xFF176B5B), strokeWidth = 2.dp)
            destinations.isEmpty() -> Text("No payout destination has been added.", color = Color(0xFF687777), fontSize = 12.sp)
            else -> destinations.forEach { destination ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(destination.displayName, color = Color(0xFF182A2A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(destination.status.uppercase(), color = if (destination.status == "verified") Color(0xFF176B5B) else Color(0xFF9A5B00), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("${destination.provider.uppercase()} · ${destination.accountMask ?: "Account masked"} · ${destination.currency}", color = Color(0xFF687777), fontSize = 11.sp)
                        if (destination.isDefault) Text("DEFAULT PAYOUT DESTINATION", color = Color(0xFF176B5B), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Text("Adding a destination does not initiate a payout. Transfers remain disabled until Paystack approves the business and the payout workflow is enabled.", color = Color(0xFF687777), fontSize = 10.sp)
    }
}

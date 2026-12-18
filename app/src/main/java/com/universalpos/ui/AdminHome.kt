package com.universalpos.ui

import com.universalpos.data.AdminRepository
import com.universalpos.data.MerchantProfile
import com.universalpos.data.PaymentTransaction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val AdminInk = Color(0xFF182A2A)
private val AdminGreen = Color(0xFF176B5B)
private val AdminMuted = Color(0xFF687777)

@Composable
fun AdminHome(onSignOut: () -> Unit) {
    val repository = remember { AdminRepository() }
    val scope = rememberCoroutineScope()
    var merchants by remember { mutableStateOf<List<MerchantProfile>>(emptyList()) }
    var transactions by remember { mutableStateOf<List<PaymentTransaction>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busyUser by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                // The authenticated admin email is routed here by UniversalPosApp.
                // Supabase RLS and the admin RPC independently enforce the allowlist.
                merchants = repository.pendingMerchants()
                transactions = repository.allTransactions()
            } catch (failure: Exception) {
                error = failure.message ?: "Unable to load administrator data."
            } finally {
                loading = false
            }
        }
    }

    fun decide(merchant: MerchantProfile, decision: String) {
        scope.launch {
            busyUser = merchant.userId
            error = null
            notice = null
            try {
                repository.reviewMerchant(merchant.userId, decision)
                notice = "${merchant.businessName} ${decision}."
                refresh()
            } catch (failure: Exception) {
                error = failure.message ?: "The review decision could not be saved."
            } finally {
                busyUser = null
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF4F7F5)) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("UNIVERSAL POS", color = AdminGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Administrator", color = AdminInk, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text("Merchant approvals · Platform transactions", color = AdminMuted, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onSignOut) { Text("Sign out") }
            }
            if (error != null) Text(error!!, color = Color(0xFFB3261E))
            if (notice != null) Text(notice!!, color = AdminGreen)
            if (loading) CircularProgressIndicator()
            else {
                Text("MERCHANT APPLICATIONS  ·  ${merchants.size}", color = AdminInk, fontWeight = FontWeight.Bold)
                if (merchants.isEmpty()) Text("No merchant applications are waiting for review.", color = AdminMuted)
                merchants.forEach { merchant ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(merchant.businessName, color = AdminInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("Contact: ${merchant.contactName.orEmpty()}", color = AdminMuted)
                            Text("Phone: ${merchant.phoneNumber.orEmpty()}", color = AdminMuted)
                            Text("Account: ${merchant.userId}", color = AdminMuted, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(enabled = busyUser != merchant.userId, onClick = { decide(merchant, "approved") }) {
                                    Text(if (busyUser == merchant.userId) "Saving…" else "Approve")
                                }
                                OutlinedButton(enabled = busyUser != merchant.userId, onClick = { decide(merchant, "rejected") }) {
                                    Text("Reject")
                                }
                            }
                        }
                    }
                }
                Text("PLATFORM TRANSACTIONS  ·  ${transactions.size} latest", color = AdminInk, fontWeight = FontWeight.Bold)
                if (transactions.isEmpty()) Text("No payment transactions recorded yet.", color = AdminMuted)
                transactions.forEach { tx ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tx.itemDescription, color = AdminInk, fontWeight = FontWeight.Bold)
                            Text("${tx.currency} ${tx.amountMinor / 100.0}  ·  ${tx.status.uppercase()}", color = AdminGreen)
                            Text("Receipt: ${tx.receiptReference}", color = AdminMuted, fontSize = 11.sp)
                            Text("Method: ${tx.paymentMethod}  ·  Payout: ${tx.payoutStatus}", color = AdminMuted, fontSize = 11.sp)
                            Text(tx.createdAt, color = AdminMuted, fontSize = 10.sp)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { refresh() }, modifier = Modifier.fillMaxWidth()) { Text("Refresh dashboard") }
        }
    }
}

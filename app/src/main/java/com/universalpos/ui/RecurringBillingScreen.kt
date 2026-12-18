package com.universalpos.ui

import com.universalpos.data.RecurringBillingRepository
import com.universalpos.data.SupabaseClientProvider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val BillingInk = Color(0xFF182A2A)
private val BillingMuted = Color(0xFF687777)
private val BillingGreen = Color(0xFF176B5B)
private val BillingCanvas = Color(0xFFF4F7F5)
private val BillingRed = Color(0xFFB3261E)

@Composable
fun RecurringBillingScreen(
    onClose: () -> Unit,
    onOpenCheckout: (String) -> Unit
) {
    val repository = remember { RecurringBillingRepository(SupabaseClientProvider.client) }
    val scope = rememberCoroutineScope()
    var dashboard by remember { mutableStateOf<JsonObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var customerName by remember { mutableStateOf("") }
    var customerEmail by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var accountReference by remember { mutableStateOf("") }
    var serviceAddress by remember { mutableStateOf("") }
    var planName by remember { mutableStateOf("") }
    var planDescription by remember { mutableStateOf("") }
    var planAmount by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("MONTHLY") }
    var selectedCustomerId by remember { mutableStateOf("") }
    var selectedPlanId by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf(java.time.LocalDate.now().plusDays(1).toString()) }
    var endDate by remember { mutableStateOf(java.time.LocalDate.now().plusYears(1).toString()) }

    fun refresh() {
        scope.launch {
            loading = true
            try {
                dashboard = repository.dashboard()
                notice = null
            } catch (error: Exception) {
                notice = error.message?.take(180) ?: "Unable to load recurring billing."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    fun saveCustomer() {
        scope.launch {
            saving = true
            notice = null
            try {
                repository.manage(buildJsonObject {
                    put("action", "create_customer")
                    put("customer_name", customerName.trim())
                    put("email", customerEmail.trim())
                    put("phone_number", customerPhone.trim())
                    put("account_reference", accountReference.trim())
                    put("service_address", serviceAddress.trim())
                })
                customerName = ""; customerEmail = ""; customerPhone = ""
                accountReference = ""; serviceAddress = ""
                notice = "Customer account saved."
                refresh()
            } catch (error: Exception) {
                notice = error.message?.take(180) ?: "Customer could not be saved."
            } finally { saving = false }
        }
    }

    fun savePlan() {
        val amount = planAmount.toBigDecimalOrNull()
        if (amount == null || amount < java.math.BigDecimal.ONE || amount.scale().coerceAtLeast(0) > 2) {
            notice = "Enter a valid plan amount of at least KES 1.00."
            return
        }
        scope.launch {
            saving = true
            notice = null
            try {
                repository.manage(buildJsonObject {
                    put("action", "create_plan")
                    put("plan_name", planName.trim())
                    put("description", planDescription.trim())
                    put("currency", "KES")
                    put("amount_minor", amount.movePointRight(2).longValueExact())
                    put("frequency", frequency.trim().uppercase())
                })
                planName = ""; planDescription = ""; planAmount = ""
                notice = "Billing plan saved."
                refresh()
            } catch (error: Exception) {
                notice = error.message?.take(180) ?: "Billing plan could not be saved."
            } finally { saving = false }
        }
    }

    fun beginSubscription() {
        if (selectedCustomerId.isBlank() || selectedPlanId.isBlank()) {
            notice = "Choose a customer and an active billing plan."
            return
        }
        if (runCatching { java.time.LocalDate.parse(startDate); java.time.LocalDate.parse(endDate) }.isFailure || endDate < startDate) {
            notice = "Enter valid dates in YYYY-MM-DD format."
            return
        }
        scope.launch {
            saving = true
            notice = null
            try {
                val result = repository.createCheckout(buildJsonObject {
                    put("customer_id", selectedCustomerId)
                    put("plan_id", selectedPlanId)
                    put("starts_on", startDate)
                    put("ends_on", endDate)
                })
                val url = result["authorization_url"]?.jsonPrimitive?.content.orEmpty()
                if (!url.startsWith("https://")) error("The payment provider did not return a secure checkout link.")
                notice = "Checkout opened. The subscription stays pending until Pesapal confirms customer authorization."
                onOpenCheckout(url)
            } catch (error: Exception) {
                notice = error.message?.take(180) ?: "Could not start subscription authorization."
            } finally { saving = false }
        }
    }

    val customers = dashboard?.get("customers")?.jsonArrayOrEmpty() ?: emptyList()
    val plans = dashboard?.get("plans")?.jsonArrayOrEmpty() ?: emptyList()
    val subscriptions = dashboard?.get("subscriptions")?.jsonArrayOrEmpty() ?: emptyList()
    val invoices = dashboard?.get("invoices")?.jsonArrayOrEmpty() ?: emptyList()

    Surface(modifier = Modifier.fillMaxSize(), color = BillingCanvas) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("RECURRING BILLING", color = BillingGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Customers & collections", color = BillingInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onClose) { Text("Close", color = BillingGreen) }
            }
            Text("Set up customer accounts and recurring plans for utilities, memberships, rent and ongoing services.", color = BillingMuted, fontSize = 13.sp)
            if (notice != null) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Text(notice!!, modifier = Modifier.padding(12.dp), color = if (notice!!.contains("could not", true) || notice!!.contains("unable", true)) BillingRed else BillingGreen, fontSize = 12.sp)
                }
            }

            SectionCard("1. Register a customer", "Use the customer's account reference, such as an electricity meter or service number.") {
                OutlinedTextField(customerName, { customerName = it }, Modifier.fillMaxWidth(), label = { Text("Customer full name") }, singleLine = true)
                OutlinedTextField(accountReference, { accountReference = it }, Modifier.fillMaxWidth(), label = { Text("Account / meter reference") }, singleLine = true)
                OutlinedTextField(customerPhone, { customerPhone = it }, Modifier.fillMaxWidth(), label = { Text("Phone number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(customerEmail, { customerEmail = it }, Modifier.fillMaxWidth(), label = { Text("Email (optional if phone supplied)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(serviceAddress, { serviceAddress = it }, Modifier.fillMaxWidth(), label = { Text("Service address (optional)") }, singleLine = true)
                Button(onClick = ::saveCustomer, enabled = !saving && customerName.trim().length >= 2 && accountReference.isNotBlank() && (customerPhone.isNotBlank() || customerEmail.isNotBlank()), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = BillingGreen)) { Text("Save customer") }
            }

            SectionCard("2. Create a billing plan", "Fixed recurring amount for this first release. Usage-based tariffs can be added as invoice generation.") {
                OutlinedTextField(planName, { planName = it }, Modifier.fillMaxWidth(), label = { Text("Plan name") }, singleLine = true, placeholder = { Text("e.g. Monthly electricity service") })
                OutlinedTextField(planDescription, { planDescription = it }, Modifier.fillMaxWidth(), label = { Text("Description (optional)") })
                OutlinedTextField(planAmount, { planAmount = it.filter { c -> c.isDigit() || c == '.' } }, Modifier.fillMaxWidth(), label = { Text("Amount (KES)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(frequency, { frequency = it.uppercase() }, Modifier.fillMaxWidth(), label = { Text("Frequency: DAILY / WEEKLY / MONTHLY / YEARLY") }, singleLine = true)
                Button(onClick = ::savePlan, enabled = !saving && planName.trim().length >= 2 && planAmount.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = BillingGreen)) { Text("Save billing plan") }
            }

            SectionCard("3. Enrol a customer", "The customer must accept recurring card billing on Pesapal's secure checkout. Nothing is charged by this screen alone.") {
                Text("Select customer", color = BillingMuted, fontSize = 12.sp)
                customers.forEach { customer ->
                    val id = customer.stringValue("id")
                    Button(onClick = { selectedCustomerId = id }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = if (selectedCustomerId == id) BillingGreen else Color(0xFF78908A))) {
                        Text("${customer.stringValue("customer_name")} · ${customer.stringValue("account_reference")}")
                    }
                }
                Text("Select active plan", color = BillingMuted, fontSize = 12.sp)
                plans.filter { it.booleanValue("is_active") }.forEach { plan ->
                    val id = plan.stringValue("id")
                    Button(onClick = { selectedPlanId = id }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = if (selectedPlanId == id) BillingGreen else Color(0xFF78908A))) {
                        Text("${plan.stringValue("plan_name")} · KES ${plan.amountKes()} / ${plan.stringValue("frequency").lowercase()}")
                    }
                }
                OutlinedTextField(startDate, { startDate = it }, Modifier.fillMaxWidth(), label = { Text("Start date (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(endDate, { endDate = it }, Modifier.fillMaxWidth(), label = { Text("End date (YYYY-MM-DD)") }, singleLine = true)
                Button(onClick = ::beginSubscription, enabled = !saving && selectedCustomerId.isNotBlank() && selectedPlanId.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = BillingGreen)) { Text("Open customer authorization checkout") }
            }

            SectionCard("Subscriptions", "A subscription becomes active only after a verified recurring payment notification.") {
                if (loading) CircularProgressIndicator()
                if (subscriptions.isEmpty()) Text("No subscriptions yet.", color = BillingMuted)
                subscriptions.forEach { sub ->
                    val subStatus = sub.stringValue("status")
                    Text("${subStatus.uppercase()} · ${sub.stringValue("provider_account_reference")}", color = BillingInk, fontWeight = FontWeight.Bold)
                    if (subStatus in listOf("pending_authorization", "active", "paused", "past_due")) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    saving = true
                                    try {
                                        repository.manage(buildJsonObject {
                                            put("action", "cancel_subscription")
                                            put("subscription_id", sub.stringValue("id"))
                                        })
                                        notice = "Subscription cancellation recorded. Confirm provider-side cancellation in the customer's Pesapal subscription controls."
                                        refresh()
                                    } catch (error: Exception) {
                                        notice = error.message?.take(180) ?: "Could not cancel subscription."
                                    } finally { saving = false }
                                }
                            },
                            enabled = !saving
                        ) { Text("Cancel subscription", color = BillingRed) }
                    }
                }
            }

            SectionCard("Recent invoices", "Provider-confirmed collections appear here.") {
                if (invoices.isEmpty()) Text("No recurring invoices yet.", color = BillingMuted)
                invoices.take(20).forEach { invoice ->
                    Text("${invoice.stringValue("invoice_number")} · KES ${invoice.amountKes()} · ${invoice.stringValue("status").uppercase()}", color = BillingInk, fontSize = 12.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = ::refresh, enabled = !loading, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = BillingGreen)) { Text("Refresh records") }
                TextButton(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Back to POS") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, color = BillingInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = BillingMuted, fontSize = 11.sp)
            content()
        }
    }
}

private fun JsonObject.stringValue(key: String): String =
    this[key]?.jsonPrimitive?.content ?: ""

private fun JsonObject.booleanValue(key: String): Boolean =
    this[key]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false

private fun JsonObject.amountKes(): String {
    val minor = this["amount_minor"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
    return java.text.NumberFormat.getNumberInstance(java.util.Locale("en", "KE")).format(minor / 100.0)
}

private fun JsonElement?.jsonArrayOrEmpty(): List<JsonObject> =
    this?.let { element -> runCatching { element.jsonArray.mapNotNull { it as? JsonObject } }.getOrNull() } ?: emptyList()

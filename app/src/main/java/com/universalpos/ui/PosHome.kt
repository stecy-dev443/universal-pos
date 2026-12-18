package com.universalpos.ui

import com.universalpos.data.PaymentTransaction
import com.universalpos.data.PayoutDestination
import com.universalpos.domain.PaymentRequestValidator
import com.universalpos.domain.ValidationError
import com.universalpos.domain.ValidationResult
import androidx.compose.foundation.background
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private val Ink = Color(0xFF182A2A)
private val Muted = Color(0xFF687777)
private val Canvas = Color(0xFFF4F7F5)
private val Green = Color(0xFF176B5B)
private val PaleGreen = Color(0xFFE3F0EA)
private val Amber = Color(0xFF9A5B00)
private val PaleAmber = Color(0xFFFFF2D8)
private val Red = Color(0xFFB3261E)
private val PaleRed = Color(0xFFFCE8E6)

@Composable
fun PosHome(
    onSignOut: () -> Unit = {},
    paymentState: PaymentUiState = PaymentUiState.Idle,
    onCollectPayment: (String, Long, String) -> Unit = { _, _, _ -> },
    onCheckPaymentStatus: (String) -> Unit = {},
    onDismissPaymentState: () -> Unit = {},
    transactions: List<PaymentTransaction> = emptyList(),
    transactionsLoading: Boolean = false,
    transactionsError: String? = null,
    onRefreshTransactions: () -> Unit = {},
    onShareReceipt: (PaymentTransaction) -> Unit = {},
    payoutDestinations: List<PayoutDestination> = emptyList(),
    payoutDestinationsLoading: Boolean = false,
    payoutSaving: Boolean = false,
    payoutError: String? = null,
    payoutSuccess: String? = null,
    onRefreshPayoutDestinations: () -> Unit = {},
    onAddMpesaDestination: (String, String) -> Unit = { _, _ -> }
) {
    var item by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var customerEmail by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }

    val busy = paymentState is PaymentUiState.Initializing ||
        paymentState is PaymentUiState.Verifying ||
        paymentState is PaymentUiState.WaitingForCheckout ||
        paymentState is PaymentUiState.Pending

    Surface(modifier = Modifier.fillMaxSize(), color = Canvas) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("UNIVERSAL POS", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Good business starts here.", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PaleGreen),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            "KENYA  ·  KES",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            color = Green,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onSignOut) {
                        Text("Sign out", color = Green, fontSize = 11.sp)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Request a payment", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Enter the sale details and the customer's email.", color = Muted, fontSize = 13.sp)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = item,
                        onValueChange = { item = it; notice = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Item or service") },
                        placeholder = { Text("e.g. Blue shirt") },
                        singleLine = true,
                        enabled = !busy
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' }; notice = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Amount (KES)") },
                        placeholder = { Text("0.00") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        leadingIcon = { Text("KES", color = Muted, fontSize = 12.sp) }
                    )
                    OutlinedTextField(
                        value = customerEmail,
                        onValueChange = { customerEmail = it; notice = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Customer email") },
                        placeholder = { Text("customer@example.com") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )

                    Text(
                        "The customer completes payment on Paystack's secure checkout. Card details never pass through Universal POS. Available payment methods depend on your Paystack account.",
                        color = Muted,
                        fontSize = 11.sp
                    )

                    Button(
                        onClick = {
                            notice = when (val validation = PaymentRequestValidator.validate(item, amount)) {
                                is ValidationResult.Invalid -> when (validation.error) {
                                    ValidationError.EMPTY_ITEM -> "Enter the item or service to continue."
                                    ValidationError.ITEM_TOO_LONG -> "Keep the item description to 120 characters or fewer."
                                    ValidationError.INVALID_AMOUNT -> "Enter at least KES 1.00, with no more than two decimal places."
                                }
                                is ValidationResult.Valid -> {
                                    if (!PaymentRequestValidator.isValidCustomerEmail(customerEmail)) {
                                        "Enter a valid customer email address."
                                    } else {
                                        onCollectPayment(
                                            validation.request.itemDescription,
                                            validation.request.amountMinor,
                                            customerEmail.trim().lowercase()
                                        )
                                        null
                                    }
                                }
                            }
                        },
                        enabled = !busy && paymentState !is PaymentUiState.Authorized,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Green)
                    ) {
                        Text("Collect payment securely", fontWeight = FontWeight.Bold)
                    }

                    if (notice != null) {
                        Text(notice!!, color = Red, fontSize = 12.sp)
                    }
                }
            }

            PaymentStatusCard(
                state = paymentState,
                onCheckPaymentStatus = onCheckPaymentStatus,
                onDismiss = onDismissPaymentState
            )

            TransactionHistorySection(
                transactions = transactions,
                isLoading = transactionsLoading,
                errorMessage = transactionsError,
                onRefresh = onRefreshTransactions,
                onShareReceipt = onShareReceipt
            )

            PayoutDestinationSection(
                destinations = payoutDestinations,
                isLoading = payoutDestinationsLoading,
                isSaving = payoutSaving,
                errorMessage = payoutError,
                successMessage = payoutSuccess,
                onRefresh = onRefreshPayoutDestinations,
                onAddMpesa = onAddMpesaDestination
            )

            Text(
                "SECURE CHECKOUT  ·  PROVIDER-VERIFIED PAYMENT STATUS",
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaleGreen, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                color = Green,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PaymentStatusCard(
    state: PaymentUiState,
    onCheckPaymentStatus: (String) -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        PaymentUiState.Idle -> Unit
        PaymentUiState.Initializing,
        is PaymentUiState.Verifying -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = Green, strokeWidth = 2.dp)
                    Text(
                        if (state is PaymentUiState.Verifying) "Confirming payment with Paystack..." else "Creating secure checkout...",
                        color = Ink,
                        fontSize = 13.sp
                    )
                }
            }
        }
        is PaymentUiState.WaitingForCheckout -> {
            StatusPanel(
                title = "Waiting for customer checkout",
                message = "The secure checkout has opened. Do not hand over the item until Universal POS confirms the payment.",
                reference = state.reference,
                receiptReference = state.receiptReference,
                background = PaleAmber,
                titleColor = Amber
            ) {
                Button(onClick = { state.reference?.let(onCheckPaymentStatus) }, colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                    Text("Check payment status")
                }
            }
        }
        is PaymentUiState.Pending -> {
            StatusPanel(
                title = "Payment still processing",
                message = "The provider has not confirmed a final result. Do not release the goods yet.",
                reference = state.reference,
                receiptReference = state.receiptReference,
                background = PaleAmber,
                titleColor = Amber
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onCheckPaymentStatus(state.reference) }, colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                        Text("Check again")
                    }
                    TextButton(onClick = onDismiss) { Text("Close", color = Green) }
                }
            }
        }
        is PaymentUiState.Authorized -> {
            StatusPanel(
                title = "Payment authorized",
                message = "${state.itemDescription} · KES ${formatKes(state.amountMinor)} · ${state.paymentMethod ?: "Paystack"}",
                reference = state.reference,
                receiptReference = state.receiptReference,
                background = PaleGreen,
                titleColor = Green
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The provider confirmed the payment. Settlement is tracked separately.", color = Muted, fontSize = 11.sp)
                    Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                        Text("New payment")
                    }
                }
            }
        }
        is PaymentUiState.Failed -> {
            StatusPanel(
                title = "Payment not confirmed",
                message = state.message,
                reference = state.reference,
                receiptReference = null,
                background = PaleRed,
                titleColor = Red
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.canRetryVerification && state.reference != null) {
                        Button(
                            onClick = { state.reference?.let(onCheckPaymentStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = Green)
                        ) {
                            Text("Check status")
                        }
                    }
                    TextButton(onClick = onDismiss) { Text("New payment", color = Green) }
                }
            }
        }
    }
}

@Composable
private fun StatusPanel(
    title: String,
    message: String,
    reference: String?,
    receiptReference: String?,
    background: Color,
    titleColor: Color,
    actions: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = background)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = titleColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(message, color = Ink, fontSize = 12.sp)
            if (reference != null) Text("Reference: $reference", color = Muted, fontSize = 10.sp)
            if (receiptReference != null) {
                Text("Receipt: $receiptReference", color = Muted, fontSize = 10.sp)
            }
            actions()
        }
    }
}

private fun formatKes(amountMinor: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale("en", "KE")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    return formatter.format(BigDecimal.valueOf(amountMinor, 2))
}

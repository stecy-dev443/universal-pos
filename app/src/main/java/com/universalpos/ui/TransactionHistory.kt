package com.universalpos.ui

import com.universalpos.data.PaymentTransaction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TransactionHistorySection(
    transactions: List<PaymentTransaction>,
    isLoading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onShareReceipt: (PaymentTransaction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Recent transactions", color = Color(0xFF182A2A), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Your latest payment records", color = Color(0xFF687777), fontSize = 12.sp)
            }
            TextButton(onClick = onRefresh, enabled = !isLoading) {
                Text("Refresh", color = Color(0xFF176B5B))
            }
        }

        when {
            isLoading -> {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = Color(0xFF176B5B), strokeWidth = 2.dp)
                        Text("Loading your transactions...", color = Color(0xFF687777), fontSize = 12.sp)
                    }
                }
            }
            errorMessage != null -> {
                HistoryMessage(
                    title = "Transactions unavailable",
                    message = errorMessage,
                    actionLabel = "Try again",
                    onAction = onRefresh
                )
            }
            transactions.isEmpty() -> {
                HistoryMessage(
                    title = "No transactions yet",
                    message = "Your payment activity will appear here after you create a checkout.",
                    actionLabel = null,
                    onAction = onRefresh
                )
            }
            else -> transactions.forEach { transaction ->
                TransactionCard(transaction = transaction, onShareReceipt = onShareReceipt)
            }
        }
    }
}

@Composable
private fun TransactionCard(
    transaction: PaymentTransaction,
    onShareReceipt: (PaymentTransaction) -> Unit
) {
    val confirmed = transaction.status == "authorized" || transaction.status == "settled"
    val statusColor = when (transaction.status) {
        "authorized", "settled" -> Color(0xFF176B5B)
        "failed", "cancelled", "refunded", "partially_refunded" -> Color(0xFFB3261E)
        else -> Color(0xFF9A5B00)
    }
    val statusLabel = transaction.status.replace('_', ' ').uppercase(Locale.ROOT)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(transaction.itemDescription, color = Color(0xFF182A2A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(formatTransactionDate(transaction.createdAt), color = Color(0xFF687777), fontSize = 10.sp)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("KES ${formatTransactionAmount(transaction.amountMinor)}", color = Color(0xFF182A2A), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(statusLabel, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text("Receipt reference: ${transaction.receiptReference}", color = Color(0xFF687777), fontSize = 10.sp)
            Text("Method: ${(transaction.providerChannel ?: transaction.paymentMethod).replace('_', ' ')}", color = Color(0xFF687777), fontSize = 10.sp)
            Text("Payout: ${transaction.payoutStatus.replace('_', ' ').uppercase(Locale.ROOT)}", color = Color(0xFF687777), fontSize = 10.sp)
            if (confirmed) {
                Button(
                    onClick = { onShareReceipt(transaction) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF176B5B))
                ) {
                    Text("Share receipt", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun HistoryMessage(
    title: String,
    message: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(title, color = Color(0xFF182A2A), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(message, color = Color(0xFF687777), fontSize = 12.sp)
            if (actionLabel != null) {
                TextButton(onClick = onAction) { Text(actionLabel, color = Color(0xFF176B5B)) }
            }
        }
    }
}

private fun formatTransactionAmount(amountMinor: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale("en", "KE")).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    return formatter.format(BigDecimal.valueOf(amountMinor, 2))
}

private fun formatTransactionDate(value: String): String = try {
    val instant = Instant.parse(value)
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale("en", "KE"))
        .withZone(ZoneId.of("Africa/Nairobi"))
        .format(instant) + " EAT"
} catch (_: Exception) {
    "Date unavailable"
}

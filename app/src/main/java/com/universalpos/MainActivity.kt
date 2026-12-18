package com.universalpos

import android.os.Bundle
import com.universalpos.domain.PaymentRequestValidator
import com.universalpos.domain.ValidationError
import com.universalpos.domain.ValidationResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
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
                PosHome()
            }
        }
    }
}

@Composable
private fun PosHome() {
    var item by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Canvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = PaleGreen),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("KENYA  ·  KES", modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Ink)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("TODAY'S COLLECTIONS", color = Color(0xFFB7C9C2), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text("KES 0.00", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Your confirmed transactions will appear here.", color = Color(0xFFD3DFDA), fontSize = 12.sp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Request a payment", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Add what the customer is buying and the amount.", color = Muted, fontSize = 13.sp)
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
                        label = { Text("Item purchased") },
                        placeholder = { Text("e.g. Blue shirt") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' }; notice = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Amount (KES)") },
                        placeholder = { Text("0.00") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        leadingIcon = { Text("KES", color = Muted, fontSize = 12.sp) }
                    )
                    Button(
                        onClick = {
                            notice = when (val validation = PaymentRequestValidator.validate(item, amount)) {
                                is ValidationResult.Invalid -> when (validation.error) {
                                    ValidationError.EMPTY_ITEM -> "Enter the item purchased to continue."
                                    ValidationError.ITEM_TOO_LONG -> "Keep the item description to 120 characters or fewer."
                                    ValidationError.INVALID_AMOUNT -> "Enter a valid amount greater than zero, with no more than two decimal places."
                                }
                                is ValidationResult.Valid -> {
                                    val request = validation.request
                                    "Review ready: ${request.itemDescription} · KES ${formatKes(request.amountMinor)}. Payment processing is not connected; nothing has been sent or charged."
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Green)
                    ) {
                        Text("Review payment request", fontWeight = FontWeight.Bold)
                    }
                    if (notice != null) {
                        Text(notice!!, color = Muted, fontSize = 12.sp)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent activity", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text("·", color = Muted)
                Text("No transactions yet", color = Muted, fontSize = 12.sp)
            }

            Spacer(Modifier.weight(1f))
            Text(
                "SECURE BY DESIGN  ·  PAYMENT PROVIDER NOT CONNECTED",
                modifier = Modifier.fillMaxWidth().background(PaleGreen, RoundedCornerShape(10.dp)).padding(12.dp),
                color = Green,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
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

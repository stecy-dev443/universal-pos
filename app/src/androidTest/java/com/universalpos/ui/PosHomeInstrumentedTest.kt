package com.universalpos.ui

import com.universalpos.data.PaymentTransaction
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PosHomeInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun invalidSaleDoesNotInvokePaymentCallback() {
        var capturedAmount: Long? = null
        composeRule.setContent {
            PosHome(onCollectPayment = { _, amount, _ -> capturedAmount = amount })
        }

        composeRule.onNodeWithText("Collect payment securely").performClick()
        composeRule.onNodeWithText("Enter the item or service to continue.").assertIsDisplayed()
        composeRule.runOnIdle { assertNull(capturedAmount) }
    }

    @Test
    fun validSalePassesExactKesMinorUnitsToPaymentCallback() {
        var capturedAmount: Long? = null
        var capturedEmail: String? = null
        composeRule.setContent {
            PosHome(
                onCollectPayment = { _, amount, email ->
                    capturedAmount = amount
                    capturedEmail = email
                }
            )
        }

        composeRule.onNodeWithText("Item or service").performTextInput("Coffee")
        composeRule.onNodeWithText("Amount (KES)").performTextInput("150.00")
        composeRule.onNodeWithText("Customer email").performTextInput("customer@example.com")
        composeRule.onNodeWithText("Collect payment securely").performClick()

        composeRule.runOnIdle {
            assertEquals(15000L, capturedAmount)
            assertEquals("customer@example.com", capturedEmail)
        }
    }

    @Test
    fun approvedMpesapayoutDestinationFormNormalizesAndSubmitsKenyanNumber() {
        var capturedName: String? = null
        var capturedPhone: String? = null
        composeRule.setContent {
            PayoutDestinationSection(
                destinations = emptyList(),
                isLoading = false,
                isSaving = false,
                errorMessage = null,
                successMessage = null,
                onRefresh = {},
                onAddMpesa = { name, phone ->
                    capturedName = name
                    capturedPhone = phone
                }
            )
        }

        composeRule.onNodeWithText("M-Pesa account holder").performTextInput("Jane Doe")
        composeRule.onNodeWithText("M-Pesa phone number").performTextInput("+254712345678")
        composeRule.onNodeWithText("Add M-Pesa destination").performClick()

        composeRule.runOnIdle {
            assertEquals("Jane Doe", capturedName)
            assertEquals("+254712345678", capturedPhone)
        }
    }

    @Test
    fun authorizedTransactionCanShareReceipt() {
        var shareInvoked = false
        val transaction = PaymentTransaction(
            id = "authorized-transaction",
            itemDescription = "Coffee",
            amountMinor = 15000L,
            currency = "KES",
            status = "authorized",
            payoutStatus = "not_started",
            paymentMethod = "paystack_checkout",
            providerChannel = "card",
            receiptReference = "UPR-TEST-002",
            providerReference = "UP-00000000-0000-0000-0000-000000000001",
            createdAt = "2026-12-18T07:00:00Z"
        )

        composeRule.setContent {
            TransactionHistorySection(
                transactions = listOf(transaction),
                isLoading = false,
                errorMessage = null,
                onRefresh = {},
                onShareReceipt = { shareInvoked = true }
            )
        }

        composeRule.onNodeWithText("Share receipt").assertIsDisplayed()
        composeRule.onNodeWithText("card", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Share receipt").performClick()
        composeRule.runOnIdle { assertTrue(shareInvoked) }
    }

    @Test
    fun retryableVerificationFailureOffersStatusCheck() {
        var checkedReference: String? = null
        composeRule.setContent {
            PosHome(
                paymentState = PaymentUiState.Failed(
                    message = "We couldn't verify the payment. Check your connection and try again.",
                    reference = "UP-00000000-0000-0000-0000-000000000002",
                    canRetryVerification = true
                ),
                onCheckPaymentStatus = { checkedReference = it }
            )
        }

        composeRule.onNodeWithText("Payment not confirmed").assertIsDisplayed()
        composeRule.onNodeWithText("Check status").performClick()
        composeRule.runOnIdle {
            assertEquals("UP-00000000-0000-0000-0000-000000000002", checkedReference)
        }
    }

    @Test
    fun pendingTransactionsCannotGeneratePaidReceipts() {
        var shareInvoked = false
        val transaction = PaymentTransaction(
            id = "test-transaction",
            itemDescription = "Coffee",
            amountMinor = 15000L,
            currency = "KES",
            status = "processing",
            payoutStatus = "not_started",
            paymentMethod = "paystack_checkout",
            providerChannel = null,
            receiptReference = "UPR-TEST-001",
            providerReference = "UP-00000000-0000-0000-0000-000000000000",
            createdAt = "2026-12-18T07:00:00Z"
        )

        composeRule.setContent {
            TransactionHistorySection(
                transactions = listOf(transaction),
                isLoading = false,
                errorMessage = null,
                onRefresh = {},
                onShareReceipt = { shareInvoked = true }
            )
        }

        composeRule.onNodeWithText("PROCESSING").assertIsDisplayed()
        composeRule.onNodeWithText("Share receipt").assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(!shareInvoked) }
    }
}

package com.universalpos.ui

import com.universalpos.data.AuthRepository
import com.universalpos.data.MerchantProfile
import com.universalpos.data.MerchantProfileRepository
import com.universalpos.data.PaymentRepository
import com.universalpos.data.PaymentTransaction
import com.universalpos.data.PayoutDestination
import com.universalpos.data.PayoutDestinationRepository
import com.universalpos.data.TransactionRepository
import com.universalpos.data.SupabaseClientProvider
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

@Composable
fun UniversalPosApp() {
    val authRepository = remember { AuthRepository(SupabaseClientProvider.client) }
    val profileRepository = remember { MerchantProfileRepository(SupabaseClientProvider.client) }
    val sessionStatus by authRepository.sessionStatus.collectAsState()
    val scope = rememberCoroutineScope()

    when (val status = sessionStatus) {
        is SessionStatus.Authenticated -> {
            val userId = status.session.user?.id
            if (userId == null) {
                MerchantStatusScreen(
                    title = "Session unavailable",
                    message = "We couldn't identify your merchant account. Sign out and sign in again.",
                    onSignOut = { scope.launch { authRepository.signOut() } }
                )
            } else if (status.session.user?.email?.equals("delmartin9690@gmail.com", ignoreCase = true) == true) {
                AdminHome(onSignOut = { scope.launch { authRepository.signOut() } })
            } else {
                MerchantGate(
                    userId = userId,
                    profileRepository = profileRepository,
                    onSignOut = { scope.launch { authRepository.signOut() } }
                )
            }
        }
        SessionStatus.Initializing -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Text("Loading secure merchant session.")
            }
        }
        is SessionStatus.NotAuthenticated, is SessionStatus.RefreshFailure -> {
            AuthScreen(authRepository = authRepository)
        }
    }
}

@Composable
private fun MerchantGate(
    userId: String,
    profileRepository: MerchantProfileRepository,
    onSignOut: () -> Unit
) {
    var profile by remember(userId) { mutableStateOf<MerchantProfile?>(null) }
    var isLoading by remember(userId) { mutableStateOf(true) }
    var hasError by remember(userId) { mutableStateOf(false) }
    var paymentState by remember(userId) { mutableStateOf<PaymentUiState>(PaymentUiState.Idle) }
    var transactions by remember(userId) { mutableStateOf<List<PaymentTransaction>>(emptyList()) }
    var transactionsLoading by remember(userId) { mutableStateOf(true) }
    var transactionsError by remember(userId) { mutableStateOf<String?>(null) }
    var payoutDestinations by remember(userId) { mutableStateOf<List<PayoutDestination>>(emptyList()) }
    var payoutDestinationsLoading by remember(userId) { mutableStateOf(true) }
    var payoutSaving by remember(userId) { mutableStateOf(false) }
    var payoutError by remember(userId) { mutableStateOf<String?>(null) }
    var payoutSuccess by remember(userId) { mutableStateOf<String?>(null) }
    val payoutRepository = remember(userId) { PayoutDestinationRepository(SupabaseClientProvider.client) }
    val paymentRepository = remember(userId) { PaymentRepository(SupabaseClientProvider.client) }
    val transactionRepository = remember(userId) { TransactionRepository(SupabaseClientProvider.client) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var inAppCardCheckoutUrl by remember { mutableStateOf<String?>(null) }

    fun refreshProfile() {
        scope.launch {
            isLoading = true
            hasError = false
            try {
                profile = profileRepository.fetchOwnProfile(userId)
            } catch (_: Exception) {
                hasError = true
            } finally {
                isLoading = false
            }
        }
    }

    fun refreshTransactions() {
        scope.launch {
            transactionsLoading = true
            transactionsError = null
            try {
                transactions = transactionRepository.fetchRecentTransactions(userId)
            } catch (_: Exception) {
                transactionsError = "Check your connection and try again. Your payment records have not been changed."
            } finally {
                transactionsLoading = false
            }
        }
    }

    fun refreshPayoutDestinations() {
        scope.launch {
            payoutDestinationsLoading = true
            payoutError = null
            try {
                payoutDestinations = payoutRepository.fetchOwnDestinations(userId)
            } catch (_: Exception) {
                payoutError = "Unable to load payout destinations. Check your connection and retry."
            } finally {
                payoutDestinationsLoading = false
            }
        }
    }

    fun addMpesaDestination(accountName: String, phoneNumber: String) {
        scope.launch {
            payoutSaving = true
            payoutError = null
            payoutSuccess = null
            try {
                val result = payoutRepository.addMpesaDestination(accountName, phoneNumber)
                payoutSuccess = if (result.alreadyExists) {
                    "This M-Pesa destination is already saved."
                } else {
                    "M-Pesa destination registered. It is pending verification and cannot receive payouts yet."
                }
                refreshPayoutDestinations()
            } catch (error: Exception) {
                payoutError = error.message?.takeIf { it.isNotBlank() }
                    ?: "The payout destination could not be saved. Please try again."
            } finally {
                payoutSaving = false
            }
        }
    }

    fun shareReceipt(transaction: PaymentTransaction) {
        val receiptText = buildString {
            appendLine("UNIVERSAL POS — PAYMENT RECEIPT")
            appendLine("Receipt: ${transaction.receiptReference}")
            appendLine("Item: ${transaction.itemDescription}")
            appendLine("Amount: ${transaction.currency} ${java.text.NumberFormat.getNumberInstance(java.util.Locale("en", "KE")).format(java.math.BigDecimal.valueOf(transaction.amountMinor, 2))}")
            appendLine("Status: ${transaction.status.uppercase(java.util.Locale.ROOT)}")
            appendLine("Customer: ${transaction.customerName.orEmpty()}")
            if (!transaction.customerPhone.isNullOrBlank()) appendLine("M-Pesa number: ${transaction.customerPhone}")
            if (!transaction.transactionLocation.isNullOrBlank()) appendLine("Location: ${transaction.transactionLocation}")
            appendLine("Payment method: ${(transaction.providerChannel ?: transaction.paymentMethod).replace('_', ' ')}")
            appendLine("Date: ${transaction.createdAt}")
            appendLine("Reference: ${transaction.providerReference.orEmpty()}")
            if (transaction.status == "settled") {
                appendLine("The provider reports that this payment has settled.")
            } else {
                appendLine("The provider has authorized this payment; settlement is tracked separately.")
            }
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Universal POS receipt ${transaction.receiptReference}")
            putExtra(Intent.EXTRA_TEXT, receiptText)
        }
        try {
            context.startActivity(Intent.createChooser(sendIntent, "Share payment receipt"))
        } catch (_: ActivityNotFoundException) {
            transactionsError = "No compatible app is available to share this receipt."
        }
    }

    fun checkPayment(reference: String) {
        scope.launch {
            paymentState = PaymentUiState.Verifying(reference)
            try {
                val result = paymentRepository.verifyPayment(reference)
                paymentState = when (result.status) {
                    "authorized", "settled" -> PaymentUiState.Authorized(
                        reference = result.reference,
                        receiptReference = result.receiptReference,
                        itemDescription = result.itemDescription,
                        amountMinor = result.amountMinor,
                        paymentMethod = result.paymentMethod
                    )
                    "failed" -> PaymentUiState.Failed(
                        message = "The payment was not completed by the provider.",
                        reference = result.reference
                    )
                    "cancelled" -> PaymentUiState.Failed(
                        message = "The customer cancelled checkout.",
                        reference = result.reference
                    )
                    "partially_refunded" -> PaymentUiState.Failed(
                        message = "The provider reports that this payment was partially refunded.",
                        reference = result.reference
                    )
                    "refunded" -> PaymentUiState.Failed(
                        message = "The provider reports that this payment was fully refunded.",
                        reference = result.reference
                    )
                    else -> PaymentUiState.Pending(
                        reference = result.reference,
                        receiptReference = result.receiptReference,
                        itemDescription = result.itemDescription,
                        amountMinor = result.amountMinor
                    )
                }
                refreshTransactions()
            } catch (_: Exception) {
                paymentState = PaymentUiState.Failed(
                    message = "We couldn't verify the payment. Check your connection and try again.",
                    reference = reference,
                    canRetryVerification = true
                )
            }
        }
    }

    fun startPayment(
        itemDescription: String,
        amountMinor: Long,
        method: String,
        customerName: String,
        customerEmail: String,
        customerPhone: String,
        transactionLocation: String
    ) {
        scope.launch {
            paymentState = PaymentUiState.Initializing
            var createdReference: String? = null
            try {
                if (method == "mpesa") {
                    val checkout = paymentRepository.initializeMpesaPayment(
                        itemDescription = itemDescription,
                        amountMinor = amountMinor,
                        customerName = customerName,
                        customerPhone = customerPhone,
                        transactionLocation = transactionLocation
                    )
                    createdReference = checkout.reference
                    paymentState = PaymentUiState.WaitingForCheckout(
                        reference = checkout.reference,
                        receiptReference = checkout.receiptReference,
                        itemDescription = itemDescription,
                        amountMinor = amountMinor,
                        paymentMethod = "mpesa"
                    )
                    refreshTransactions()
                } else {
                    val checkout = paymentRepository.initializePayment(
                        itemDescription = itemDescription,
                        amountMinor = amountMinor,
                        customerEmail = customerEmail,
                        customerName = customerName,
                        transactionLocation = transactionLocation
                    )
                    createdReference = checkout.reference
                    paymentState = PaymentUiState.WaitingForCheckout(
                        reference = checkout.reference,
                        receiptReference = checkout.receiptReference,
                        itemDescription = itemDescription,
                        amountMinor = amountMinor,
                        paymentMethod = "card"
                    )
                    refreshTransactions()
                    inAppCardCheckoutUrl = checkout.authorizationUrl
                }
            } catch (error: Exception) {
                val message = error.message.orEmpty().lowercase()
                val friendlyMessage = when {
                    "not fully configured" in message || "not configured" in message || "503" in message ->
                        "The selected payment provider is not fully configured. Contact the administrator."
                    "merchant approval" in message || "403" in message ->
                        "Your merchant profile must be approved before collecting payments."
                    else -> "We couldn't start the payment. Check the details and try again."
                }
                paymentState = PaymentUiState.Failed(
                    message = friendlyMessage,
                    reference = createdReference,
                    canRetryVerification = createdReference != null
                )
            }
        }
    }

    LaunchedEffect(userId) {
        refreshTransactions()
        refreshPayoutDestinations()
    }

    LaunchedEffect(userId) {
        try {
            profile = profileRepository.fetchOwnProfile(userId)
        } catch (_: Exception) {
            hasError = true
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(userId) {
        PaymentDeepLinkEvents.incomingReferences.collect { reference ->
            checkPayment(reference)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    when {
        isLoading -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Text("Loading merchant profile.")
            }
        }
        hasError -> MerchantStatusScreen(
            title = "Profile unavailable",
            message = "We couldn't load your merchant profile. Check your connection, then retry.",
            onSignOut = onSignOut,
            onRetry = { refreshProfile() }
        )
        profile == null -> MerchantStatusScreen(
            title = "Profile not found",
            message = "Your account exists, but its merchant profile could not be found. Contact support before accepting payments.",
            onSignOut = onSignOut,
            onRetry = { refreshProfile() }
        )
        else -> when (profile!!.onboardingStatus) {
            "incomplete" -> MerchantOnboardingScreen(
                profile = profile!!,
                repository = profileRepository,
                onSubmitted = { refreshProfile() },
                onSignOut = onSignOut
            )
            "pending_review" -> MerchantStatusScreen(
                title = "Profile under review",
                message = "Your merchant details have been submitted. Live payment tools unlock after approval.",
                onSignOut = onSignOut
            )
            "approved" -> PosHome(
                onSignOut = onSignOut,
                paymentState = paymentState,
                onCollectPayment = ::startPayment,
                onCheckPaymentStatus = ::checkPayment,
                onDismissPaymentState = { paymentState = PaymentUiState.Idle },
                transactions = transactions,
                transactionsLoading = transactionsLoading,
                transactionsError = transactionsError,
                onRefreshTransactions = ::refreshTransactions,
                onShareReceipt = ::shareReceipt,
                payoutDestinations = payoutDestinations,
                payoutDestinationsLoading = payoutDestinationsLoading,
                payoutSaving = payoutSaving,
                payoutError = payoutError,
                payoutSuccess = payoutSuccess,
                onRefreshPayoutDestinations = ::refreshPayoutDestinations,
                onAddMpesaDestination = ::addMpesaDestination,
                onOpenRecurringCheckout = { url -> inAppCardCheckoutUrl = url }
            )
            "suspended" -> MerchantStatusScreen(
                title = "Merchant account suspended",
                message = "Payment tools are unavailable. Contact support for assistance.",
                onSignOut = onSignOut
            )
            else -> MerchantStatusScreen(
                title = "Account status unavailable",
                message = "Your merchant profile has an unrecognized status. Contact support.",
                onSignOut = onSignOut
            )
        }
    }
    inAppCardCheckoutUrl?.let { checkoutUrl ->
        InAppCardCheckout(
            checkoutUrl = checkoutUrl,
            onClose = { inAppCardCheckoutUrl = null },
            onPaymentReturn = { reference ->
                inAppCardCheckoutUrl = null
                checkPayment(reference)
            }
        )
    }
}
}

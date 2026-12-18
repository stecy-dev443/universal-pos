package com.universalpos.ui

sealed interface PaymentUiState {
    data object Idle : PaymentUiState
    data object Initializing : PaymentUiState
    data class WaitingForCheckout(
        val reference: String,
        val receiptReference: String,
        val itemDescription: String,
        val amountMinor: Long,
        val paymentMethod: String = "card"
    ) : PaymentUiState
    data class Verifying(val reference: String) : PaymentUiState
    data class Authorized(
        val reference: String,
        val receiptReference: String,
        val itemDescription: String,
        val amountMinor: Long,
        val paymentMethod: String?
    ) : PaymentUiState
    data class Pending(
        val reference: String,
        val receiptReference: String,
        val itemDescription: String,
        val amountMinor: Long
    ) : PaymentUiState
    data class Failed(
        val message: String,
        val reference: String? = null,
        val canRetryVerification: Boolean = false
    ) : PaymentUiState
}

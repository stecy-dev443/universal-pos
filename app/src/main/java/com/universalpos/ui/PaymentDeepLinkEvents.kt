package com.universalpos.ui

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

object PaymentDeepLinkEvents {
    private val references = Channel<String>(Channel.BUFFERED)
    val incomingReferences = references.receiveAsFlow()

    fun emit(reference: String) {
        references.trySend(reference)
    }
}

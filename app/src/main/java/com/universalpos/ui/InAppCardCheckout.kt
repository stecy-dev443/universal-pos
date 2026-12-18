package com.universalpos.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView

private val CheckoutGreen = Color(0xFF176B5B)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppCardCheckout(
    checkoutUrl: String,
    onClose: () -> Unit,
    onPaymentReturn: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            color = Color.White,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Secure card checkout", color = CheckoutGreen)
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.setSupportMultipleWindows(false)
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): Boolean {
                                    val uri = request.url
                                    if (uri.scheme == "universalpos" && uri.host == "payment-result") {
                                        val reference = uri.getQueryParameter("reference")
                                        if (reference != null && reference.matches(Regex("^UP-[0-9a-fA-F-]{36}$"))) {
                                            onPaymentReturn(reference)
                                        }
                                        return true
                                    }
                                    return uri.scheme != "https" && uri.scheme != "http"
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    if (url != null) {
                                        val uri = Uri.parse(url)
                                        if (uri.scheme == "universalpos" && uri.host == "payment-result") {
                                            val reference = uri.getQueryParameter("reference")
                                            if (reference != null && reference.matches(Regex("^UP-[0-9a-fA-F-]{36}$"))) {
                                                onPaymentReturn(reference)
                                            }
                                        }
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    handler?.cancel()
                                }
                            }
                            loadUrl(checkoutUrl)
                        }
                    },
                    update = { view ->
                        if (view.url == null) view.loadUrl(checkoutUrl)
                    }
                )
                Text(
                    "Your card details are entered directly into the payment provider's secure checkout. Universal POS does not collect or store card numbers or CVV.",
                    color = Color(0xFF687777)
                )
                Button(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CheckoutGreen)
                ) {
                    Text("Close checkout")
                }
            }
        }
    }
}

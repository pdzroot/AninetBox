package com.aninetbox.android.ui.watch

import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** Opens an official provider page inside AninetBox; provider restrictions remain in force. */
@Composable
fun OfficialWatchScreen(title: String, url: String, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var pageError by remember { mutableStateOf<String?>(null) }
    val parsed = remember(url) { runCatching { Uri.parse(url) }.getOrNull() }
    val safeUrl = parsed?.takeIf { it.scheme.equals("https", true) || it.scheme.equals("http", true) }
        ?.takeIf { !it.host.isNullOrBlank() }
        ?.toString()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(parsed?.host.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { pageError = null; reloadKey++ }) {
                Icon(Icons.Rounded.Refresh, "Reload page")
            }
        }
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, Modifier.fillMaxWidth())
        Box(Modifier.fillMaxSize()) {
            if (safeUrl == null) {
                Text("This watch link is not a valid HTTP(S) page.", Modifier.align(Alignment.Center).padding(24.dp))
            } else {
                val webView = remember(safeUrl, reloadKey) {
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = true
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setSupportMultipleWindows(false)
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme?.lowercase()
                                // Keep normal web navigation inside AninetBox, and block app/deep links.
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageFinished(view: WebView, loadedUrl: String) {
                                pageError = null
                                progress = 100
                            }

                            override fun onReceivedError(
                                view: WebView,
                                request: WebResourceRequest,
                                error: android.webkit.WebResourceError,
                            ) {
                                if (request.isForMainFrame) pageError = "The provider page could not be loaded. Check your connection or try again later."
                            }
                        }
                        loadUrl(safeUrl)
                    }
                }
                DisposableEffect(webView) {
                    onDispose {
                        webView.stopLoading()
                        webView.destroy()
                    }
                }
                AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
                pageError?.let { message ->
                    Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = Color(0xEE171A22)) {
                        Text(message, Modifier.padding(16.dp), color = Color.White, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

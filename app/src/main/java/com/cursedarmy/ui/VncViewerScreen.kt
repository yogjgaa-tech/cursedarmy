package com.cursedarmy.ui

import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController

@Composable
fun VncViewerScreen(nav: NavController, vmId: String) {
    var web by remember { mutableStateOf<WebView?>(null) }
    val context = LocalContext.current
    DisposableEffect(Unit) {
        onDispose { web?.destroy(); web = null }
    }
    LaunchedEffect(vmId) {
        repeat(12) {
            delay(1_000)
            web?.let { view ->
                if (view.url == null || view.url == "about:blank") {
                    view.loadUrl("http://127.0.0.1:6080/vnc.html?host=127.0.0.1&port=6080&path=websockify&autoconnect=true")
                }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Ctrl", "Alt", "Tab", "Esc").forEach { key ->
                TextButton(onClick = {
                    val jsKey = when (key) {
                        "Ctrl" -> "Control"
                        "Alt" -> "Alt"
                        "Tab" -> "Tab"
                        else -> "Escape"
                    }
                    web?.evaluateJavascript(
                        "window.dispatchEvent(new KeyboardEvent('keydown',{key:'$jsKey',bubbles:true}));" +
                            "window.dispatchEvent(new KeyboardEvent('keyup',{key:'$jsKey',bubbles:true}));",
                        null
                    )
                }) { Text(key) }
            }
            TextButton(onClick = { nav.popBackStack() }) { Text("Close") }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    webChromeClient = object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest) {
                            // This WebView only loads our app-owned localhost noVNC origin.
                            request.grant(request.resources)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                            error: android.webkit.WebResourceError
                        ) {
                            if (request.isForMainFrame) {
                                view.postDelayed({
                                    view.loadUrl("http://127.0.0.1:6080/vnc.html?host=127.0.0.1&port=6080&path=websockify&autoconnect=true")
                                }, 1_500)
                            }
                        }
                    }
                    web = this
                    loadUrl("http://127.0.0.1:6080/vnc.html?host=127.0.0.1&port=6080&path=websockify&autoconnect=true")
                }
            },
            update = { web = it }
        )
    }
}

package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.ViewGroup
import android.webkit.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.AdBlocker
import com.example.data.BrowserDatabase
import com.example.ui.viewmodel.BrowserViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserWebView(
    tabId: String,
    url: String,
    isIncognito: Boolean,
    viewModel: BrowserViewModel,
    onWebViewCreated: (WebView) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val db = remember { BrowserDatabase.getDatabase(context) }

    // Use a key matching tabId so WebView recreates if needed, but holds instance correctly
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )

                // Configure standard settings for Via Browser style lightweight performance
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    
                    // Support video rendering
                    mediaPlaybackRequiresUserGesture = false
                    
                    // Enable Zoom support
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                }

                // Setup secure rules
                configureSecurity(this, isIncognito)

                webViewClient = object : WebViewClient() {
                    // AdBlock request interception
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        val requestUrl = request.url.toString()
                        
                        // Check if ad blocking is enabled
                        if (viewModel.isAdBlockEnabled.value) {
                            if (AdBlocker.shouldBlock(requestUrl)) {
                                val host = request.url.host ?: "Ad Server"
                               
                                // Dispatch adblock message log to UI console thread safely
                                CoroutineScope(Dispatchers.Main).launch {
                                    viewModel.addLog(
                                        com.example.ui.viewmodel.LogType.ADBLOCK,
                                        "Đã chặn quảng cáo: $host"
                                    )
                                }
                                // Block request by returning empty data
                                return WebResourceResponse("text/plain", "UTF-8", null)
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        viewModel.updateTabState(tabId) { 
                            it.copy(
                                url = url ?: "", 
                                isLoading = true, 
                                progress = 10,
                                canGoBack = view?.canGoBack() ?: false,
                                canGoForward = view?.canGoForward() ?: false
                            ) 
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        val pageUrl = url ?: ""
                        val pageTitle = view?.title ?: pageUrl
                        
                        viewModel.updateTabState(tabId) { 
                            it.copy(
                                url = pageUrl, 
                                title = if (pageTitle.isNotEmpty()) pageTitle else "Đã tải xong",
                                isLoading = false, 
                                progress = 100,
                                canGoBack = view?.canGoBack() ?: false,
                                canGoForward = view?.canGoForward() ?: false
                            ) 
                        }

                        // Register item in history (handled inside ViewModel for incognito validation)
                        viewModel.registerHistory(pageTitle, pageUrl)

                        // Fetch & inject matching extensions (UserScripts) in IO thread, run in Main thread
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                val activeScripts = db.userScriptDao().getActiveScripts()
                                withContext(Dispatchers.Main) {
                                    for (script in activeScripts) {
                                        if (matchesPattern(pageUrl, script.matchPattern)) {
                                            view?.evaluateJavascript(script.scriptCode, null)
                                            viewModel.addLog(
                                                com.example.ui.viewmodel.LogType.SECURITY,
                                                "Đã thực thi Tiện ích [${script.name}]"
                                            )
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                // Ignore script engine evaluation exceptions on blank frames
                            }
                        }
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        viewModel.updateTabState(tabId) { 
                            it.copy(
                                canGoBack = view?.canGoBack() ?: false,
                                canGoForward = view?.canGoForward() ?: false
                            ) 
                        }
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        super.onProgressChanged(view, newProgress)
                        viewModel.updateTabState(tabId) { it.copy(progress = newProgress) }
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        super.onReceivedTitle(view, title)
                        if (!title.isNullOrEmpty()) {
                            viewModel.updateTabState(tabId) { it.copy(title = title) }
                        }
                    }
                }

                // Pass the reference up to manage navigation
                onWebViewCreated(this)
                
                // Finally load the target page
                loadUrl(url)
            }
        },
        update = { webView ->
            // Apply security configurations to update active parameters
            configureSecurity(webView, isIncognito)
            
            // If the target URL has changed from composition, trigger load
            val currentWebUrl = webView.url ?: ""
            if (url != "about:blank" && currentWebUrl != url) {
                webView.loadUrl(url)
            }
        }
    )
}

/**
 * Configure standard security parameters for normal vs absolutely secure incognito modes.
 */
private fun configureSecurity(webView: WebView, isIncognito: Boolean) {
    webView.settings.apply {
        if (isIncognito) {
            // Disable persistent cash and database caches
            cacheMode = WebSettings.LOAD_NO_CACHE
            databaseEnabled = false
            domStorageEnabled = false
            saveFormData = false
            
            // Clear current in-memory cookie managers
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(false)
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
            
            webView.clearCache(true)
            webView.clearHistory()
            webView.clearFormData()
        } else {
            cacheMode = WebSettings.LOAD_DEFAULT
            databaseEnabled = true
            domStorageEnabled = true
            saveFormData = true
            
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
        }
    }
}

/**
 * Helper wildcard matching function for userscripts matching.
 */
fun matchesPattern(url: String, pattern: String): Boolean {
    if (pattern == "*" || pattern == "") return true
    try {
        val regexStr = pattern
            .replace(".", "\\.")
            .replace("*", ".*")
        val regex = Regex(regexStr, RegexOption.IGNORE_CASE)
        return url.contains(pattern) || url.matches(regex)
    } catch (e: Exception) {
        return url.contains(pattern)
    }
}

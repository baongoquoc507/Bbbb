package com.example.data

import android.net.Uri
import android.util.Log

object AdBlocker {
    private const val TAG = "AdBlocker"

    // High performance host suffix blocklist
    private val blockedHosts = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "adnxs.com",
        "adtech.de",
        "pubmatic.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "adcolony.com",
        "applovin.com",
        "unity3d.com",
        "mopub.com",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "mgid.com",
        "propellerads.com",
        "adguard.com",
        "adservice.google.com",
        "adservice.google.co.vi",
        "pagead2.googlesyndication.com",
        "static.doubleclick.net",
        "fls-na.amazon-adsystem.com",
        "amazon-adsystem.com",
        "analytics.google.com",
        "scorecardresearch.com",
        "quantserve.com"
    )

    // Keywords containing inside ad domains
    private val blockKeywords = listOf(
        "/ads/",
        "showad.js",
        "google_ads",
        "pagead/js",
        "gampad",
        "banner_ad",
        "advertis",
        "tracking-pixel",
        "telemetry",
        "popup-ads",
        "adserver",
        "ad-delivery"
    )

    /**
     * Determine if a web request resource should be blocked.
     */
    fun shouldBlock(urlString: String): Boolean {
        try {
            val uri = Uri.parse(urlString)
            val host = uri.host?.lowercase() ?: return false

            // 1. Direct host suffix checking O(1)
            for (blocked in blockedHosts) {
                if (host == blocked || host.endsWith(".$blocked")) {
                    Log.d(TAG, "🚫 Blocked host match: $host for URL: $urlString")
                    return true
                }
            }

            // 2. Keyword matching inside URL
            val urlLower = urlString.lowercase()
            for (keyword in blockKeywords) {
                if (urlLower.contains(keyword)) {
                    Log.d(TAG, "🚫 Blocked keyword '$keyword' match: $urlString")
                    return true
                }
            }
        } catch (e: Exception) {
            // Ignore parse errors from malformed web resource sub-urls
        }
        return false
    }
}

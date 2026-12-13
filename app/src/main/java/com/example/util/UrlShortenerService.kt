package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Patterns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class UrlShortenResult {
    data class Success(
        val originalUrl: String,
        val shortUrl: String,
        val provider: String = "is.gd"
    ) : UrlShortenResult()

    data class Error(val message: String) : UrlShortenResult()
}

object UrlShortenerService {

    const val NETWORK_ERROR_MESSAGE =
        "Network error: Couldn't reach the server. Check your network settings, make sure you have an active data plan, or contact your service provider."

    private val defaultClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    }

    fun normalizeAndValidateUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        val withScheme = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains("://") -> return null
            else -> "https://$trimmed"
        }

        return if (Patterns.WEB_URL.matcher(withScheme).matches()) {
            withScheme
        } else {
            null
        }
    }

    suspend fun shortenUrl(
        context: Context,
        rawInput: String
    ): UrlShortenResult = shortenUrlWithEndpoints(
        rawInput = rawInput,
        isOnlineCheck = { isOnline(context) },
        httpClient = defaultClient
    )

    suspend fun shortenUrlWithEndpoints(
        rawInput: String,
        isOnlineCheck: () -> Boolean,
        httpClient: OkHttpClient = defaultClient,
        primaryEndpoint: String = "https://is.gd/create.php",
        fallbackEndpoint: String = "https://v.gd/create.php"
    ): UrlShortenResult = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeAndValidateUrl(rawInput)
            ?: return@withContext UrlShortenResult.Error(
                "Please enter a valid web URL (e.g. https://example.com/page)."
            )

        if (!isOnlineCheck()) {
            return@withContext UrlShortenResult.Error(NETWORK_ERROR_MESSAGE)
        }

        val encodedUrl = URLEncoder.encode(normalizedUrl, "UTF-8")

        // Attempt 1: is.gd
        val primaryShort = executeShortenRequest(
            httpClient = httpClient,
            requestUrl = "$primaryEndpoint?format=json&url=$encodedUrl"
        )
        if (!primaryShort.isNullOrBlank()) {
            return@withContext UrlShortenResult.Success(
                originalUrl = normalizedUrl,
                shortUrl = primaryShort,
                provider = "is.gd"
            )
        }

        // Retry once with v.gd before surfacing error
        val fallbackShort = executeShortenRequest(
            httpClient = httpClient,
            requestUrl = "$fallbackEndpoint?format=json&url=$encodedUrl"
        )
        if (!fallbackShort.isNullOrBlank()) {
            return@withContext UrlShortenResult.Success(
                originalUrl = normalizedUrl,
                shortUrl = fallbackShort,
                provider = "v.gd"
            )
        }

        UrlShortenResult.Error(NETWORK_ERROR_MESSAGE)
    }

    private fun executeShortenRequest(
        httpClient: OkHttpClient,
        requestUrl: String
    ): String? {
        return try {
            val request = Request.Builder()
                .url(requestUrl)
                .get()
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful || bodyStr.isBlank()) {
                    return null
                }
                val json = JSONObject(bodyStr)
                val shortUrl = json.optString("shorturl", "").trim()
                if (shortUrl.isNotBlank() && (shortUrl.startsWith("http://") || shortUrl.startsWith("https://"))) {
                    shortUrl
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}

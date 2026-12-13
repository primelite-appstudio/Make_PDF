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
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed class UrlShortenResult {
    data class Success(val originalUrl: String, val shortUrl: String) : UrlShortenResult()
    data class Error(val message: String) : UrlShortenResult()
}

object UrlShortenerService {

    private val client: OkHttpClient by lazy {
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

    suspend fun shortenUrl(context: Context, rawInput: String): UrlShortenResult = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeAndValidateUrl(rawInput)
            ?: return@withContext UrlShortenResult.Error(
                "Please enter a valid web URL (e.g. https://example.com/page)."
            )

        if (!isOnline(context)) {
            return@withContext UrlShortenResult.Error(
                "You appear to be offline. Connect to the internet to shorten URLs."
            )
        }

        try {
            val encodedUrl = URLEncoder.encode(normalizedUrl, "UTF-8")
            val endpoint = "https://is.gd/create.php?format=json&url=$encodedUrl"

            val request = Request.Builder()
                .url(endpoint)
                .get()
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()

                if (bodyStr.isNotBlank()) {
                    try {
                        val json = JSONObject(bodyStr)
                        if (json.has("shorturl")) {
                            val shortUrl = json.getString("shorturl")
                            if (shortUrl.isNotBlank()) {
                                return@withContext UrlShortenResult.Success(normalizedUrl, shortUrl)
                            }
                        }
                        if (json.has("errormessage")) {
                            val err = json.getString("errormessage")
                            return@withContext UrlShortenResult.Error(
                                err.ifBlank { "is.gd rejected this URL." }
                            )
                        }
                    } catch (_: Exception) {
                        // Fall through to HTTP status check
                    }
                }

                if (!response.isSuccessful) {
                    return@withContext UrlShortenResult.Error(
                        "Server returned error ${response.code}. Please try again."
                    )
                }

                UrlShortenResult.Error("Unexpected response from is.gd. Please try again.")
            }
        } catch (e: UnknownHostException) {
            UrlShortenResult.Error("Cannot reach is.gd. Check your internet connection.")
        } catch (e: SocketTimeoutException) {
            UrlShortenResult.Error("Request timed out while contacting is.gd. Please retry.")
        } catch (e: IOException) {
            UrlShortenResult.Error("Network error: ${e.message ?: "Unable to connect"}")
        } catch (e: Exception) {
            UrlShortenResult.Error("Failed to shorten URL: ${e.message ?: "Unknown error"}")
        }
    }
}

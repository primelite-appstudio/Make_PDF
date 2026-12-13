package com.example

import com.example.util.UrlShortenResult
import com.example.util.UrlShortenerService
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UrlShortenerServiceTest {

    @Test
    fun `primary is_gd success returns shortened url and url-encodes input`() = runTest {
        val requestedUrls = mutableListOf<String>()
        val client = fakeHttpClient { url ->
            requestedUrls += url
            jsonResponse(url, 200, """{"shorturl":"https://is.gd/abc123"}""")
        }

        val result = UrlShortenerService.shortenUrlWithEndpoints(
            rawInput = "example.com/path?a=1&b=hello+world",
            isOnlineCheck = { true },
            httpClient = client
        )

        assertTrue(result is UrlShortenResult.Success)
        val success = result as UrlShortenResult.Success
        assertEquals("https://is.gd/abc123", success.shortUrl)
        assertEquals("is.gd", success.provider)
        assertEquals(1, requestedUrls.size)
        assertTrue(requestedUrls.first().startsWith("https://is.gd/create.php?format=json&url="))
        assertTrue(requestedUrls.first().contains("https%3A%2F%2Fexample.com"))
    }

    @Test
    fun `when is_gd fails retries once with v_gd and succeeds`() = runTest {
        val requestedHosts = mutableListOf<String>()
        val client = fakeHttpClient { url ->
            if (url.contains("is.gd")) {
                requestedHosts += "is.gd"
                jsonResponse(url, 503, """{"errorcode":4,"errormessage":"Service down"}""")
            } else {
                requestedHosts += "v.gd"
                jsonResponse(url, 200, """{"shorturl":"https://v.gd/fallback9"}""")
            }
        }

        val result = UrlShortenerService.shortenUrlWithEndpoints(
            rawInput = "https://developer.android.com/compose",
            isOnlineCheck = { true },
            httpClient = client
        )

        assertTrue(result is UrlShortenResult.Success)
        val success = result as UrlShortenResult.Success
        assertEquals("https://v.gd/fallback9", success.shortUrl)
        assertEquals("v.gd", success.provider)
        assertEquals(listOf("is.gd", "v.gd"), requestedHosts)
    }

    @Test
    fun `when offline returns exact network error message without calling network`() = runTest {
        var calls = 0
        val client = fakeHttpClient { url ->
            calls++
            jsonResponse(url, 200, """{"shorturl":"https://is.gd/never"}""")
        }

        val result = UrlShortenerService.shortenUrlWithEndpoints(
            rawInput = "https://example.com",
            isOnlineCheck = { false },
            httpClient = client
        )

        assertTrue(result is UrlShortenResult.Error)
        assertEquals(UrlShortenerService.NETWORK_ERROR_MESSAGE, (result as UrlShortenResult.Error).message)
        assertEquals(0, calls)
    }

    @Test
    fun `when both is_gd and v_gd fail returns exact network error message without raw details`() = runTest {
        var attempts = 0
        val client = OkHttpClient.Builder()
            .addInterceptor {
                attempts++
                throw IOException("Raw socket reset by peer 502")
            }
            .build()

        val result = UrlShortenerService.shortenUrlWithEndpoints(
            rawInput = "https://example.com/docs",
            isOnlineCheck = { true },
            httpClient = client
        )

        assertTrue(result is UrlShortenResult.Error)
        assertEquals(UrlShortenerService.NETWORK_ERROR_MESSAGE, (result as UrlShortenResult.Error).message)
        assertEquals(2, attempts)
    }

    private fun fakeHttpClient(handler: (String) -> Response): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain -> handler(chain.request().url.toString()) }
            .build()
    }

    private fun jsonResponse(url: String, code: Int, body: String): Response {
        val req = okhttp3.Request.Builder().url(url).build()
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }
}

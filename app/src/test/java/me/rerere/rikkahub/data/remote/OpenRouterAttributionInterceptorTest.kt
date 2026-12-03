package me.rerere.rikkahub.data.remote

import me.rerere.rikkahub.data.datastore.NetworkSetting
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenRouterAttributionInterceptorTest {
    private var setting = NetworkSetting()

    /** 第二个拦截器直接返回响应，请求不会真的发出去，只记下经过 attribution 之后的请求头 */
    private fun capture(url: String, customHeaders: Map<String, String> = emptyMap()): Request {
        val captured = mutableListOf<Request>()
        val client = OkHttpClient.Builder()
            .addInterceptor(OpenRouterAttributionInterceptor { setting })
            .addInterceptor { chain ->
                captured += chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()
        val request = Request.Builder().url(url).apply {
            customHeaders.forEach { (name, value) -> header(name, value) }
        }.build()
        client.newCall(request).execute().close()
        return captured.single()
    }

    @Test
    fun `adds default identity to openrouter requests`() {
        val request = capture("https://openrouter.ai/api/v1/chat/completions")

        assertEquals("RikkaHub", request.header("X-Title"))
        assertEquals("https://rikka-ai.com", request.header("HTTP-Referer"))
    }

    @Test
    fun `uses the configured identity`() {
        setting = NetworkSetting(openRouterAppTitle = " RokkaHub ", openRouterAppUrl = "https://example.com")

        val request = capture("https://openrouter.ai/api/v1/chat/completions")

        assertEquals("RokkaHub", request.header("X-Title"))
        assertEquals("https://example.com", request.header("HTTP-Referer"))
    }

    @Test
    fun `blank setting sends no header`() {
        setting = NetworkSetting(openRouterAppTitle = "  ", openRouterAppUrl = "")

        val request = capture("https://openrouter.ai/api/v1/chat/completions")

        assertNull(request.header("X-Title"))
        assertNull(request.header("HTTP-Referer"))
    }

    @Test
    fun `leaves headers set on the request alone`() {
        val request = capture(
            url = "https://openrouter.ai/api/v1/chat/completions",
            customHeaders = mapOf("X-Title" to "my-app", "HTTP-Referer" to "https://mine.example"),
        )

        assertEquals("my-app", request.header("X-Title"))
        assertEquals("https://mine.example", request.header("HTTP-Referer"))
    }

    @Test
    fun `other hosts are untouched`() {
        val request = capture("https://api.openai.com/v1/chat/completions")

        assertNull(request.header("X-Title"))
        assertNull(request.header("HTTP-Referer"))
    }

    @Test
    fun `only the exact openrouter host matches`() {
        val request = capture("https://openrouter.ai.example.com/v1/chat/completions")

        assertNull(request.header("X-Title"))
    }
}

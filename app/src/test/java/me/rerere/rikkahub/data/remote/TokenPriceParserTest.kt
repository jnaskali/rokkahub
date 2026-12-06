package me.rerere.rikkahub.data.remote

import me.rerere.rikkahub.data.ai.TokenPrice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenPriceParserTest {
    private fun entry(id: String, pricing: String) = """{"id":"$id","object":"model","pricing":$pricing}"""

    private fun parse(source: TokenPriceSource, vararg entries: String) =
        TokenPriceParser.parse(source, """{"object":"list","data":[${entries.joinToString(",")}]}""")

    @Test
    fun openRouterPricesArePerToken() {
        val prices = parse(
            TokenPriceSource.OPENROUTER,
            entry(
                "z-ai/glm-5.3",
                """{"prompt":"0.00000006","completion":"0.00000036","input_cache_read":"0.000000003"}"""
            ),
            entry("m/x", """{"prompt":"0.000001","completion":"0.000006"}"""),
            entry("m/no-price", """{"prompt":"-1","completion":"-1"}"""),
            """{"id":"not-priced"}""",
        )
        assertEquals(
            mapOf(
                "z-ai/glm-5.3" to TokenPrice(input = 0.06, cachedInput = 0.003, output = 0.36),
                "m/x" to TokenPrice(input = 1.0, cachedInput = 1.0, output = 6.0),
            ),
            prices,
        )
    }

    @Test
    fun nanoGptPricesArePerMillionExceptCache() {
        val prices = parse(
            TokenPriceSource.NANO_GPT,
            entry(
                "z-ai/glm-5.3",
                """{"prompt":0.6,"completion":1.1,"cacheReadInputPer1kTokens":0.0002,"currency":"USD"}"""
            ),
        )
        assertEquals(mapOf("z-ai/glm-5.3" to TokenPrice(input = 0.6, cachedInput = 0.2, output = 1.1)), prices)
    }

    @Test
    fun tensorXPrices() {
        val prices = parse(
            TokenPriceSource.TENSORX,
            entry(
                "qwen/qwen4-35b-a3b",
                """{"input_usd_per_million":0.06,"output_usd_per_million":0.36,"cached_input_usd_per_million":0.003,
                   "reasoning_usd_per_million":0,"reasoning_pricing":{"mode":"included_in_output"}}""",
            ),
            entry("chatterbox-turbo", "null"),
            """{"id":"no-pricing","mode":"audio_speech"}""",
        )
        assertEquals(
            mapOf("qwen/qwen4-35b-a3b" to TokenPrice(input = 0.06, cachedInput = 0.003, output = 0.36)),
            prices,
        )
    }

    @Test
    fun brokenBodiesGiveNoPrices() {
        assertTrue(TokenPriceParser.parse(TokenPriceSource.OPENROUTER, "not json").isEmpty())
        assertTrue(TokenPriceParser.parse(TokenPriceSource.OPENROUTER, """{"data":"x"}""").isEmpty())
        assertTrue(parse(TokenPriceSource.OPENROUTER, entry("a", """{"prompt":1}""")).isEmpty())
    }

    @Test
    fun sourcesAreDetectedFromTheHost() {
        val fetcher = TokenPriceFetcher(client = okhttp3.OkHttpClient())
        fun provider(url: String) = me.rerere.ai.provider.ProviderSetting.OpenAI(baseUrl = url)

        assertEquals(TokenPriceSource.OPENROUTER, fetcher.sourceOf(provider("https://openrouter.ai/api/v1")))
        assertEquals(TokenPriceSource.NANO_GPT, fetcher.sourceOf(provider("https://nano-gpt.com/api/v1/")))
        assertEquals(TokenPriceSource.TENSORX, fetcher.sourceOf(provider("https://api.tensorx.ai/v1")))
        assertNull(fetcher.sourceOf(provider("https://api.openai.com/v1")))
        // 伪装成这几家的域名不算
        assertNull(fetcher.sourceOf(provider("https://notopenrouter.ai/v1")))
        assertNull(fetcher.sourceOf(provider("https://evil.com/openrouter.ai")))
    }
}

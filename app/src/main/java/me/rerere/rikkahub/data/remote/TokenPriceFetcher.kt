package me.rerere.rikkahub.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.provider.ProviderSetting
import me.rerere.common.http.await
import me.rerere.rikkahub.data.ai.TokenPrice
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

private const val TAG = "TokenPriceFetcher"
private val json = Json { ignoreUnknownKeys = true }

/** 在自己的模型列表接口里带价格的提供商，按 base URL 的域名识别 */
enum class TokenPriceSource {
    OPENROUTER,
    NANO_GPT,
    TENSORX,
}

/**
 * 从提供商的模型列表接口读取各模型的价格。
 * 只对 [TokenPriceSource] 里的几家生效，其余提供商返回 null。
 */
class TokenPriceFetcher(
    private val client: OkHttpClient,
) {
    fun sourceOf(provider: ProviderSetting): TokenPriceSource? {
        if (provider !is ProviderSetting.ApiKey) return null
        val host = provider.baseUrl.toHttpUrlOrNull()?.host ?: return null
        return when {
            host.isSubdomainOf("openrouter.ai") -> TokenPriceSource.OPENROUTER
            host.isSubdomainOf("nano-gpt.com") -> TokenPriceSource.NANO_GPT
            host.isSubdomainOf("tensorx.ai") -> TokenPriceSource.TENSORX
            else -> null
        }
    }

    /** 模型 ID → 价格；请求失败时返回 null，只打日志 */
    suspend fun fetch(provider: ProviderSetting.ApiKey, source: TokenPriceSource): Map<String, TokenPrice>? =
        withContext(Dispatchers.IO) {
            val baseUrl = provider.baseUrl.trimEnd('/')
            val url = when (source) {
                TokenPriceSource.OPENROUTER -> "$baseUrl/models"
                TokenPriceSource.NANO_GPT -> "$baseUrl/models?detailed=true"
                TokenPriceSource.TENSORX -> "$baseUrl/models"
            }
            val request = Request.Builder()
                .url(url)
                .apply {
                    // 多个 key 用逗号分隔时取第一个
                    provider.apiKey.split(",").firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        header("Authorization", "Bearer $it")
                    }
                    provider.customHeaders.forEach { header(it.name, it.value) }
                }
                .get()
                .build()

            runCatching {
                client.newCall(request).await().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    val body = response.body?.string() ?: error("Empty body")
                    TokenPriceParser.parse(source, body)
                }
            }.onFailure { Log.w(TAG, "Failed to fetch prices from $url", it) }
                .getOrNull()
        }

    private fun String.isSubdomainOf(domain: String): Boolean = this == domain || endsWith(".$domain")
}

/** 解析各家模型列表接口里的 pricing 字段，统一成每百万 token 的美元价格 */
internal object TokenPriceParser {
    fun parse(source: TokenPriceSource, body: String): Map<String, TokenPrice> {
        val data = runCatching<JsonArray?> {
            json.parseToJsonElement(body).jsonObject["data"] as? JsonArray
        }.getOrNull() ?: return emptyMap()
        val entries = data.mapNotNull { element ->
            val model = element as? JsonObject ?: return@mapNotNull null
            val id = model["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            // 不计费的模型 pricing 是 null
            val pricing = model["pricing"] as? JsonObject ?: return@mapNotNull null
            priceOf(source, pricing)?.let { id to it }
        }
        return entries.toMap()
    }

    private fun priceOf(source: TokenPriceSource, pricing: JsonObject): TokenPrice? {
        val (input, cached, output) = when (source) {
            // OpenRouter 按单个 token 计价
            TokenPriceSource.OPENROUTER -> Triple(
                pricing["prompt"]?.price?.times(1_000_000),
                pricing["input_cache_read"]?.price?.times(1_000_000),
                pricing["completion"]?.price?.times(1_000_000),
            )

            // NanoGPT 按 1M 计价，缓存价例外，按 1K 计价
            TokenPriceSource.NANO_GPT -> Triple(
                pricing["prompt"]?.price,
                pricing["cacheReadInputPer1kTokens"]?.price?.times(1_000),
                pricing["completion"]?.price,
            )

            TokenPriceSource.TENSORX -> Triple(
                pricing["input_usd_per_million"]?.price,
                pricing["cached_input_usd_per_million"]?.price,
                pricing["output_usd_per_million"]?.price,
            )
        }
        val cachedInput = cached ?: input ?: return null
        return TokenPrice(input = input ?: return null, cachedInput = cachedInput, output = output ?: return null)
    }

    // 价格可能是字符串也可能是数字
    private val JsonElement.price: Double?
        get() = (this as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 }
}

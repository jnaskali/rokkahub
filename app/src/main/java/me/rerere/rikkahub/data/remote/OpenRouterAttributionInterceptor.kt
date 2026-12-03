package me.rerere.rikkahub.data.remote

import me.rerere.rikkahub.data.datastore.NetworkSetting
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 给发往 OpenRouter 的请求带上应用标识（X-Title / HTTP-Referer），OpenRouter 用这两个请求头区分接入的应用。
 *
 * 请求上已有的同名请求头（比如提供商配置的自定义请求头）优先；设置里留空的不发送。
 */
class OpenRouterAttributionInterceptor(
    private val networkSetting: () -> NetworkSetting,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != OPENROUTER_HOST) return chain.proceed(request)

        val setting = networkSetting()
        val builder = request.newBuilder()
        if (request.header("X-Title") == null) {
            setting.openRouterAppTitle.trim().takeIf { it.isNotEmpty() }?.let {
                builder.header("X-Title", it)
            }
        }
        if (request.header("HTTP-Referer") == null) {
            setting.openRouterAppUrl.trim().takeIf { it.isNotEmpty() }?.let {
                builder.header("HTTP-Referer", it)
            }
        }
        return chain.proceed(builder.build())
    }

    private companion object {
        const val OPENROUTER_HOST = "openrouter.ai"
    }
}

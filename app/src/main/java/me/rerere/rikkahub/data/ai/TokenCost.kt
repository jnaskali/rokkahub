package me.rerere.rikkahub.data.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.db.dao.DayModelUsage
import me.rerere.rikkahub.data.db.dao.TokenCostDAO
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale
import kotlin.uuid.Uuid

/** 每百万 token 的价格，单位美元 */
data class TokenPrice(
    val input: Double,
    val cachedInput: Double,
    val output: Double,
)

/**
 * 模型的价格；输入、输出都设置了才有。缓存命中价没设置时按输入价算。
 */
fun Model.tokenPriceOrNull(): TokenPrice? {
    val input = inputPrice?.takeIf { it.isFinite() && it >= 0 } ?: return null
    val output = outputPrice?.takeIf { it.isFinite() && it >= 0 } ?: return null
    val cached = cachedInputPrice?.takeIf { it.isFinite() && it >= 0 } ?: input
    return TokenPrice(input = input, cachedInput = cached, output = output)
}

fun Model.withTokenPrice(price: TokenPrice): Model = copy(
    inputPrice = price.input,
    cachedInputPrice = price.cachedInput,
    outputPrice = price.output,
)

// 存下来的价格经过 JSON 往返，比较时留一点误差
fun TokenPrice.sameAs(other: TokenPrice): Boolean =
    Math.abs(input - other.input) < 1e-9 && Math.abs(cachedInput - other.cachedInput) < 1e-9 &&
        Math.abs(output - other.output) < 1e-9

/** 模型上存的价格和提供商当前的价格不一样 */
data class TokenPriceChange(
    val modelId: Uuid,
    val from: TokenPrice,
    val to: TokenPrice,
)

data class TokenPriceSync(
    /** 没有价格的模型，直接填上 */
    val fills: List<Model>,
    /** 价格变了的模型，要不要覆盖由用户决定 */
    val changes: List<TokenPriceChange>,
)

/**
 * 比对模型上的价格和提供商当前的价格。设置了 [Model.pricesPinned] 的模型和提供商没有报价的模型不参与。
 */
fun syncTokenPrices(models: List<Model>, fetched: Map<String, TokenPrice>): TokenPriceSync {
    val fills = mutableListOf<Model>()
    val changes = mutableListOf<TokenPriceChange>()
    models.forEach { model ->
        if (model.pricesPinned) return@forEach
        val remote = fetched[model.modelId] ?: return@forEach
        val local = model.tokenPriceOrNull()
        if (local == null) {
            fills += model.withTokenPrice(remote)
        } else if (!local.sameAs(remote)) {
            changes += TokenPriceChange(model.id, local, remote)
        }
    }
    return TokenPriceSync(fills = fills, changes = changes)
}

/** 价格的紧凑写法：去掉多余的 0，0.60 写成 $0.6 */
fun TokenPrice.toShortString(): String = listOf(input, cachedInput, output)
    .joinToString(" / ") { "$" + BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }

/** 一次请求或一段统计的输入（未命中缓存）、缓存和输出三部分花费（美元） */
data class TokenCostBreakdown(
    val input: Double,
    val cached: Double,
    val output: Double,
) {
    val total: Double get() = input + cached + output
}

/** 这几项 token 按价格拆分出的花费（美元） */
fun TokenPrice.costBreakdownOf(promptTokens: Long, completionTokens: Long, cachedTokens: Long): TokenCostBreakdown {
    val safePrompt = promptTokens.coerceAtLeast(0)
    val cached = cachedTokens.coerceIn(0, safePrompt)
    val uncached = safePrompt - cached
    val safeCompletion = completionTokens.coerceAtLeast(0)
    return TokenCostBreakdown(
        input = uncached * input / 1_000_000.0,
        cached = cached * cachedInput / 1_000_000.0,
        output = safeCompletion * output / 1_000_000.0,
    )
}

/** 这几项 token 按价格算出的花费（美元） */
fun TokenPrice.costOf(promptTokens: Long, completionTokens: Long, cachedTokens: Long): Double =
    costBreakdownOf(promptTokens, completionTokens, cachedTokens).total

/**
 * 某个助手每个本地日期的花费（美元）：聊天回复、标题生成这类带助手 ID 的请求都算。
 * 只算设置了价格的模型的请求，没有任何模型设置价格时返回空表。
 */
fun TokenCostDAO.dailyTokenCosts(
    providers: List<ProviderSetting>,
    assistantId: Uuid,
): Flow<Map<LocalDate, Double>> =
    getDailyUsageByModel(assistantId.toString()).toDailyTokenCosts(providers)

/**
 * 所有助手每个本地日期的花费（美元）：包含全部带助手 ID 的请求，给 IM 模式首页会话列表用。
 */
fun TokenCostDAO.allDailyTokenCosts(
    providers: List<ProviderSetting>,
): Flow<Map<LocalDate, Double>> =
    getAllAssistantDailyUsageByModel().toDailyTokenCosts(providers)

private fun Flow<List<DayModelUsage>>.toDailyTokenCosts(
    providers: List<ProviderSetting>,
): Flow<Map<LocalDate, Double>> = map { rows ->
    val models = providers.flatMap { it.models }
    val costs = mutableMapOf<LocalDate, Double>()
    rows.forEach { row ->
        val price = findTokenPrice(models, row.modelId, row.modelName) ?: return@forEach
        val cost = price.costOf(row.promptTokens, row.completionTokens, row.cachedTokens)
        if (cost <= 0) return@forEach
        val date = runCatching { LocalDate.parse(row.day) }.getOrNull() ?: return@forEach
        costs[date] = (costs[date] ?: 0.0) + cost
    }
    costs
}

// 流水记的是模型的 Uuid；模型被删了就按 API 名称找同名的模型（有首选列表时先在里面找）
internal fun findModelForUsage(
    models: List<Model>,
    modelId: String?,
    modelName: String?,
    preferredModels: List<Model>? = null,
): Model? {
    val byId = modelId
        ?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        ?.let { id -> models.find { it.id == id } }
    if (byId != null) return byId
    val name = modelName ?: return null
    return preferredModels?.find { it.modelId == name } ?: models.find { it.modelId == name }
}

internal fun findTokenPrice(
    models: List<Model>,
    modelId: String?,
    modelName: String?,
    preferredModels: List<Model>? = null,
): TokenPrice? = findModelForUsage(models, modelId, modelName, preferredModels)?.tokenPriceOrNull()

private val SMALL_COST_PRECISION = MathContext(4, RoundingMode.HALF_UP)

/** 花费金额：0.01 以上保留两位小数，更小的保留四位有效数字并以普通小数展开（不用科学计数法） */
fun formatTokenCost(cost: Double): String = when {
    !cost.isFinite() || cost <= 0 -> "$0.00"
    cost >= 0.01 -> String.format(Locale.US, "$%.2f", cost)
    else -> "$" + BigDecimal.valueOf(cost)
        .round(SMALL_COST_PRECISION)
        .stripTrailingZeros()
        .toPlainString()
}

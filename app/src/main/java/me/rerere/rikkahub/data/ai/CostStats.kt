package me.rerere.rikkahub.data.ai

import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.db.dao.StatsUsageRow
import me.rerere.rikkahub.data.db.dao.TokenCostDAO
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.uuid.Uuid

data class ProviderUsageItem(
    // 提供商已删除且找不到所属模型时为空
    val name: String?,
    val totalTokens: Long,
)

data class CostTotals(
    val inputCost: Double = 0.0,
    val cachedCost: Double = 0.0,
    val outputCost: Double = 0.0,
) {
    val totalCost: Double get() = inputCost + cachedCost + outputCost
}

data class CostPoint(
    // 按天时是当天，按月时是当月 1 号
    val date: LocalDate,
    val inputCost: Double,
    val cachedCost: Double,
    val outputCost: Double,
) {
    val totalCost: Double get() = inputCost + cachedCost + outputCost
}

data class CostRankingItem(
    // 模型或提供商已删除且没有名称快照时为空
    val name: String?,
    val cost: Double,
)

data class CostSourceItem(
    val source: String,
    val cost: Double,
)

data class CostStats(
    val days: Int?,
    val byMonth: Boolean,
    val totals: CostTotals,
    val points: List<CostPoint>,
    val byModel: List<CostRankingItem>,
    val byProvider: List<CostRankingItem>,
    val bySource: List<CostSourceItem>,
    val totalTokens: Long,
    val unpricedTokens: Long,
    val providerTokens: List<ProviderUsageItem>,
) {
    /** 没设价格的 token 占比（整数百分比）；全都有价格或没有用量时为空 */
    val unpricedPercent: Int?
        get() {
            if (totalTokens <= 0 || unpricedTokens <= 0) return null
            if (unpricedTokens >= totalTokens) return 100
            return ((unpricedTokens * 100.0) / totalTokens).roundToInt().coerceIn(1, 99)
        }
}

/** 查出统计页需要的提供商 token 排行和花费统计 */
suspend fun TokenCostDAO.loadCostStats(
    providers: List<ProviderSetting>,
    days: Int?,
    since: Long,
    today: LocalDate = LocalDate.now(),
): CostStats {
    val byMonth = days == null
    val rows = getStatsUsage(if (byMonth) "%Y-%m" else "%Y-%m-%d", since)
    return computeCostStats(rows = rows, providers = providers, days = days, today = today)
}

/**
 * 把用量聚合行和当前提供商配置汇总成花费统计和按提供商的 token 排行。
 * 归并规则：
 * - 提供商按 provider_id 匹配；旧回填记录缺 provider_id 时按 model_id 找所属提供商；仍找不到归入未知提供商
 * - 模型价格按 model_id 匹配，模型已删时按 API 名称先在所属提供商、再在全部模型里找
 */
fun computeCostStats(
    rows: List<StatsUsageRow>,
    providers: List<ProviderSetting>,
    days: Int?,
    today: LocalDate = LocalDate.now(),
): CostStats {
    val byMonth = days == null
    val allModels = providers.flatMap { it.models }
    val providersById = providers.associateBy { it.id }
    val providerByModelId = buildMap {
        providers.forEach { provider ->
            provider.models.forEach { model -> put(model.id, provider) }
        }
    }

    var totalInput = 0.0
    var totalCached = 0.0
    var totalOutput = 0.0
    var totalTokens = 0L
    var unpricedTokens = 0L

    val bucketAcc = mutableMapOf<String, MutableCostTotals>()
    val modelCostAcc = mutableMapOf<String, NamedDouble>()
    val providerCostAcc = mutableMapOf<String, NamedDouble>()
    val providerTokenAcc = mutableMapOf<String, NamedLong>()
    val sourceCostAcc = mutableMapOf<String, Double>()

    rows.forEach { row ->
        val parsedProviderId = row.providerId?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        val parsedModelId = row.modelId?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        val provider = parsedProviderId?.let { providersById[it] }
            ?: parsedModelId?.let { providerByModelId[it] }
        val providerKey = provider?.id?.toString().orEmpty()
        val providerName = provider?.name?.ifBlank { null }

        val rowTokens = row.promptTokens.coerceAtLeast(0) + row.completionTokens.coerceAtLeast(0)
        totalTokens += rowTokens
        if (rowTokens > 0) {
            val acc = providerTokenAcc.getOrPut(providerKey) { NamedLong(providerName, 0L) }
            acc.value += rowTokens
        }

        val model = findModelForUsage(
            models = allModels,
            modelId = row.modelId,
            modelName = row.modelName,
            preferredModels = provider?.models,
        )
        val price = model?.tokenPriceOrNull()
        if (price == null) {
            unpricedTokens += rowTokens
            return@forEach
        }

        val breakdown = price.costBreakdownOf(row.promptTokens, row.completionTokens, row.cachedTokens)
        if (breakdown.total <= 0) return@forEach

        totalInput += breakdown.input
        totalCached += breakdown.cached
        totalOutput += breakdown.output

        row.bucket?.let { bucket ->
            bucketAcc.getOrPut(bucket) { MutableCostTotals() }.add(breakdown)
        }

        val modelName =
            model.displayName.ifBlank { null } ?: model.modelId.ifBlank { null } ?: row.modelName?.ifBlank { null }
        val modelKey = model.id.toString()
        modelCostAcc.getOrPut(modelKey) { NamedDouble(modelName, 0.0) }.value += breakdown.total

        providerCostAcc.getOrPut(providerKey) { NamedDouble(providerName, 0.0) }.value += breakdown.total
        sourceCostAcc[row.source] = (sourceCostAcc[row.source] ?: 0.0) + breakdown.total
    }

    val points = if (byMonth) {
        monthlyCostPoints(bucketAcc, today)
    } else {
        dailyCostPoints(bucketAcc, today.minusDays(days - 1L), today)
    }

    return CostStats(
        days = days,
        byMonth = byMonth,
        totals = CostTotals(inputCost = totalInput, cachedCost = totalCached, outputCost = totalOutput),
        points = points,
        byModel = modelCostAcc.values
            .sortedByDescending { it.value }
            .map { CostRankingItem(name = it.name, cost = it.value) },
        byProvider = providerCostAcc.values
            .sortedByDescending { it.value }
            .map { CostRankingItem(name = it.name, cost = it.value) },
        bySource = sourceCostAcc.entries
            .sortedByDescending { it.value }
            .map { CostSourceItem(source = it.key, cost = it.value) },
        totalTokens = totalTokens,
        unpricedTokens = unpricedTokens,
        providerTokens = providerTokenAcc.values
            .sortedByDescending { it.value }
            .map { ProviderUsageItem(name = it.name, totalTokens = it.value) },
    )
}

private class MutableCostTotals(
    var input: Double = 0.0,
    var cached: Double = 0.0,
    var output: Double = 0.0,
) {
    fun add(breakdown: TokenCostBreakdown) {
        input += breakdown.input
        cached += breakdown.cached
        output += breakdown.output
    }
}

private class NamedDouble(val name: String?, var value: Double)
private class NamedLong(val name: String?, var value: Long)

private fun dailyCostPoints(
    buckets: Map<String, MutableCostTotals>,
    start: LocalDate,
    today: LocalDate,
): List<CostPoint> = generateSequence(start) { it.plusDays(1) }
    .takeWhile { !it.isAfter(today) }
    .map { date -> buckets[date.toString()].toPoint(date) }
    .toList()

private fun monthlyCostPoints(
    buckets: Map<String, MutableCostTotals>,
    today: LocalDate,
): List<CostPoint> {
    val byMonth = buckets.mapNotNull { (key, value) ->
        runCatching { YearMonth.parse(key) to value }.getOrNull()
    }.toMap()
    val first = byMonth.keys.minOrNull() ?: return emptyList()
    val current = YearMonth.from(today)
    return generateSequence(first) { it.plusMonths(1) }
        .takeWhile { !it.isAfter(current) }
        .map { month -> byMonth[month].toPoint(month.atDay(1)) }
        .toList()
}

private fun MutableCostTotals?.toPoint(date: LocalDate) = CostPoint(
    date = date,
    inputCost = this?.input ?: 0.0,
    cachedCost = this?.cached ?: 0.0,
    outputCost = this?.output ?: 0.0,
)

private val NICE_COST_STEPS = longArrayOf(10, 15, 20, 25, 30, 40, 50, 60, 80, 100)
private val AXIS_COST_PRECISION = MathContext(4, RoundingMode.HALF_UP)

/** 金额坐标轴上限：取 (1, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10) × 10^n 里不小于最大值的那个 */
internal fun niceCeilCost(value: Double): Double {
    if (!value.isFinite() || value <= 0.0) return 0.0
    val exponent = floor(log10(value)).toInt()
    val unit = BigDecimal.ONE.scaleByPowerOfTen(exponent - 1)
    val target = BigDecimal.valueOf(value)
    val step = NICE_COST_STEPS.firstOrNull { unit.multiply(BigDecimal.valueOf(it)) >= target } ?: 100L
    return unit.multiply(BigDecimal.valueOf(step)).toDouble()
}

/** 金额刻度标签：不出现科学计数法，去掉末尾多余的 0 */
internal fun formatCostAxis(value: Double): String {
    if (!value.isFinite() || value <= 0.0) return "$0"
    val (scaled, unit) = when {
        value >= 1_000_000 -> value / 1_000_000.0 to "M"
        value >= 1_000 -> value / 1_000.0 to "K"
        else -> value to ""
    }
    val text = BigDecimal.valueOf(scaled)
        .round(AXIS_COST_PRECISION)
        .stripTrailingZeros()
        .toPlainString()
    return "$$text$unit"
}

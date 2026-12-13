package me.rerere.rikkahub.data.ai

import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.db.dao.StatsUsageRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import kotlin.uuid.Uuid

class CostStatsTest {
    private val providerA = ProviderSetting.OpenAI(id = Uuid.random(), name = "Alpha")
    private val providerB = ProviderSetting.OpenAI(id = Uuid.random(), name = "Beta")

    private val cheap =
        Model(id = Uuid.random(), modelId = "cheap", displayName = "Cheap", inputPrice = 1.0, outputPrice = 2.0)
    private val cached = Model(
        id = Uuid.random(),
        modelId = "cached",
        displayName = "Cached",
        inputPrice = 2.0,
        cachedInputPrice = 0.2,
        outputPrice = 8.0,
    )
    private val free = Model(id = Uuid.random(), modelId = "free", displayName = "Free")

    private val providers = listOf(
        providerA.copyProvider(models = listOf(cheap, free)),
        providerB.copyProvider(models = listOf(cached)),
    )

    private val today: LocalDate = LocalDate.of(2026, 12, 13)

    @Test
    fun costsAreSplitIntoInputCachedAndOutputPerModel() {
        val stats = computeCostStats(
            rows = listOf(
                row(
                    bucket = "2026-12-12",
                    providerA,
                    cheap,
                    "CHAT",
                    promptTokens = 1_000_000,
                    completionTokens = 500_000
                ),
                row(
                    bucket = "2026-12-12",
                    providerB,
                    cached,
                    "TITLE",
                    promptTokens = 1_000_000,
                    completionTokens = 0,
                    cachedTokens = 400_000
                ),
                // 自由模型没有价格：计入未定价的 token，不产生花费
                row(bucket = "2026-12-12", providerA, free, "CHAT", promptTokens = 300_000, completionTokens = 0),
            ),
            providers = providers,
            days = 7,
            today = today,
        )

        assertEquals(1.0 + 1.2, stats.totals.inputCost, 1e-9)
        assertEquals(1.0, stats.totals.outputCost, 1e-9)
        assertEquals(0.08, stats.totals.cachedCost, 1e-9)
        assertEquals(3.28, stats.totals.totalCost, 1e-9)
        assertEquals(listOf("Cheap", "Cached"), stats.byModel.map { it.name })
        assertDoubles(listOf(2.0, 1.28), stats.byModel.map { it.cost })
        assertEquals(listOf("Alpha", "Beta"), stats.byProvider.map { it.name })
        assertDoubles(listOf(2.0, 1.28), stats.byProvider.map { it.cost })
        assertEquals(listOf("CHAT", "TITLE"), stats.bySource.map { it.source })
        assertDoubles(listOf(2.0, 1.28), stats.bySource.map { it.cost })
        // 0.3M / 2.8M 的 token 未定价
        assertEquals(11, stats.unpricedPercent)
        assertEquals(listOf("Alpha" to 1_800_000L, "Beta" to 1_000_000L), stats.providerTokens.map {
            it.name to
                it.totalTokens
        })
    }

    @Test
    fun dailyPointsFillDaysWithoutUsage() {
        val stats = computeCostStats(
            rows = listOf(
                row(bucket = "2026-12-13", providerA, cheap, "CHAT", promptTokens = 1_000_000, completionTokens = 0)
            ),
            providers = providers,
            days = 7,
            today = today,
        )

        assertEquals(7, stats.points.size)
        assertEquals(LocalDate.of(2026, 12, 7), stats.points.first().date)
        assertEquals(0.0, stats.points.first().totalCost, 0.0)
        assertEquals(1.0, stats.points.last().totalCost, 1e-9)
    }

    @Test
    fun monthlyPointsStartAtTheFirstMonthWithUsage() {
        val stats = computeCostStats(
            rows = listOf(
                row(bucket = "2026-10", providerA, cheap, "CHAT", promptTokens = 1_000_000, completionTokens = 0),
                row(bucket = "2026-12", providerA, cheap, "CHAT", promptTokens = 2_000_000, completionTokens = 0),
            ),
            providers = providers,
            days = null,
            today = today,
        )

        assertEquals(true, stats.byMonth)
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), stats.points.map { it.date.toString().substring(0, 7) })
        assertEquals(0.0, stats.points[1].totalCost, 0.0)
    }

    @Test
    fun deletedModelsAreMatchedByNameWithinTheProviderFirst() {
        val sameNameElsewhere =
            Model(id = Uuid.random(), modelId = "gone", displayName = "Other", inputPrice = 50.0, outputPrice = 50.0)
        val providers = providers + providerB.copyProvider(models = providerB.models + sameNameElsewhere)

        val stats = computeCostStats(
            rows = listOf(
                // 模型本身已删，但同名的模型在它所属的提供商 Beta 里：按名称用 Beta 的价格，不用 Alpha 的
                StatsUsageRow("2026-12-13", providerB.id.toString(), null, "gone", "CHAT", 1_000_000, 0, 0),
                // 没有 provider_id 的旧记录：按 model_id 找所属提供商 Beta
                StatsUsageRow("2026-12-13", null, cached.id.toString(), "cached", "CHAT", 1_000_000, 0, 0),
                // 提供商和模型都已删除：归入未知提供商，没有价格
                StatsUsageRow("2026-12-13", Uuid.random().toString(), null, "vanished", "CHAT", 1_000_000, 0, 0),
            ),
            providers = providers,
            days = 7,
            today = today,
        )

        assertEquals(52.0, stats.totals.totalCost, 1e-9)
        assertEquals(33, stats.unpricedPercent)
        assertEquals(listOf("Beta" to 52.0), stats.byProvider.map { it.name to it.cost })
        assertEquals(listOf("Beta" to 2_000_000L, null to 1_000_000L), stats.providerTokens.map {
            it.name to
                it.totalTokens
        })
    }

    @Test
    fun nothingIsUnpricedOrMissingWhenEveryModelHasAPrice() {
        val stats = computeCostStats(
            rows = listOf(row("2026-12-13", providerA, cheap, "CHAT", promptTokens = 10, completionTokens = 10)),
            providers = providers,
            days = 7,
            today = today,
        )
        assertNull(stats.unpricedPercent)
        assertEquals(0.00003, stats.totals.totalCost, 1e-12)
    }

    @Test
    fun axisCeilingIsANiceNumber() {
        assertEquals(0.0, niceCeilCost(0.0), 0.0)
        assertEquals(0.001, niceCeilCost(0.0009), 1e-12)
        assertEquals(0.0015, niceCeilCost(0.0012), 1e-12)
        assertEquals(0.01, niceCeilCost(0.009999), 1e-12)
        assertEquals(0.02, niceCeilCost(0.0151), 1e-12)
        assertEquals(15.0, niceCeilCost(11.4), 1e-9)
        assertEquals(100.0, niceCeilCost(99.0), 1e-9)
    }

    @Test
    fun axisLabelsNeverUseExponentNotation() {
        assertEquals("$0", formatCostAxis(0.0))
        assertEquals("$0.0005", formatCostAxis(0.0005))
        assertEquals("$0.001", formatCostAxis(0.001))
        assertEquals("$0.75", formatCostAxis(0.75))
        assertEquals("$2.5K", formatCostAxis(2500.0))
        assertEquals("$1.25M", formatCostAxis(1_250_000.0))
    }

    private fun assertDoubles(expected: List<Double>, actual: List<Double>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertEquals(e, a, 1e-9) }
    }

    private fun row(
        bucket: String,
        provider: ProviderSetting,
        model: Model,
        source: String,
        promptTokens: Long,
        completionTokens: Long,
        cachedTokens: Long = 0,
    ) = StatsUsageRow(
        bucket = bucket,
        providerId = provider.id.toString(),
        modelId = model.id.toString(),
        modelName = model.modelId,
        source = source,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        cachedTokens = cachedTokens,
    )
}

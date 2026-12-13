package me.rerere.rikkahub.data.ai

import me.rerere.ai.provider.Model
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TokenCostTest {
    @Test
    fun priceRequiresInputAndOutput() {
        assertNull(Model().tokenPriceOrNull())
        assertNull(Model(inputPrice = 1.0).tokenPriceOrNull())
        assertNull(Model(outputPrice = 2.0).tokenPriceOrNull())
        assertNull(Model(inputPrice = 1.0, outputPrice = -1.0).tokenPriceOrNull())
        assertEquals(
            TokenPrice(input = 1.0, cachedInput = 1.0, output = 2.0),
            Model(inputPrice = 1.0, outputPrice = 2.0).tokenPriceOrNull()
        )
        assertEquals(
            TokenPrice(input = 1.0, cachedInput = 0.1, output = 2.0),
            Model(inputPrice = 1.0, cachedInputPrice = 0.1, outputPrice = 2.0).tokenPriceOrNull()
        )
    }

    @Test
    fun costIsPerMillionTokens() {
        val price = TokenPrice(input = 2.0, cachedInput = 0.2, output = 8.0)
        assertEquals(0.0041, price.costOf(promptTokens = 1_500, completionTokens = 250, cachedTokens = 500), 1e-12)
        // 缓存比输入多时不会算出负数
        assertEquals(8.0E-4, price.costOf(promptTokens = 0, completionTokens = 100, cachedTokens = 500), 1e-12)
    }

    @Test
    fun syncFillsMissingPricesAndReportsChangedOnes() {
        val a = Model(modelId = "a")
        val b = Model(modelId = "b", inputPrice = 0.6, outputPrice = 1.1)
        val c = Model(modelId = "c", inputPrice = 1.0, outputPrice = 2.0)
        val pinned = Model(modelId = "pinned", inputPrice = 9.0, outputPrice = 9.0, pricesPinned = true)
        val unknown = Model(modelId = "unknown", inputPrice = 1.0, outputPrice = 1.0)
        val fetched = mapOf(
            "a" to TokenPrice(input = 0.06, cachedInput = 0.003, output = 0.36),
            "b" to TokenPrice(input = 0.6, cachedInput = 0.6, output = 1.1),
            "c" to TokenPrice(input = 3.0, cachedInput = 0.75, output = 15.0),
            "pinned" to TokenPrice(input = 1.0, cachedInput = 1.0, output = 1.0),
        )

        val sync = syncTokenPrices(listOf(a, b, c, pinned, unknown), fetched)

        assertEquals(listOf(a.copy(inputPrice = 0.06, cachedInputPrice = 0.003, outputPrice = 0.36)), sync.fills)
        assertEquals(
            listOf(TokenPriceChange(c.id, TokenPrice(1.0, 1.0, 2.0), TokenPrice(3.0, 0.75, 15.0))),
            sync.changes,
        )
    }

    @Test
    fun shortStringListsInputCachedOutput() {
        assertEquals("$0.6 / $0.2 / $1.1", TokenPrice(0.6, 0.2, 1.1).toShortString())
        assertEquals("$0 / $0 / $0", TokenPrice(0.0, 0.0, 0.0).toShortString())
    }

    @Test
    fun smallCostsKeepSignificantDigits() {
        assertEquals("$0.00", formatTokenCost(0.0))
        assertEquals("$0.001234", formatTokenCost(0.001234))
        assertEquals("$0.009999", formatTokenCost(0.009999))
        // 比 0.0001 还小的金额也写成带前导 0 的小数，不用科学计数法
        assertEquals("$0.00002412", formatTokenCost(2.412e-05))
        assertEquals("$0.00002413", formatTokenCost(2.4126e-05))
        assertEquals("$0.00001", formatTokenCost(1e-05))
        assertEquals("$0.00", formatTokenCost(Double.NaN))
        assertEquals("$0.00", formatTokenCost(-1.0))
        assertEquals("$0.12", formatTokenCost(0.1234))
        assertEquals("$12.35", formatTokenCost(12.346))
    }
}

package me.rerere.rikkahub.ui.pages.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Dollar01
import me.rerere.hugeicons.stroke.Upload02
import me.rerere.hugeicons.stroke.Zap
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.CostPoint
import me.rerere.rikkahub.data.ai.CostStats
import me.rerere.rikkahub.data.ai.UsageSource
import me.rerere.rikkahub.data.ai.formatCostAxis
import me.rerere.rikkahub.data.ai.formatTokenCost
import me.rerere.rikkahub.data.ai.niceCeilCost
import me.rerere.rikkahub.ui.theme.CustomColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// 排行里单独列出的条目数，其余并成「其他」
private const val RANKING_LIMIT = 8

/**
 * 统计页的 "Cost" 部分：和上游的 "Token usage" 同一时间段筛选，卡片样式也一致。
 * 总花费、输入/缓存/输出拆分、每天（全部范围时每月）的柱状图，以及按模型、提供商、来源的排行。
 * 这个范围里没有任何用量时什么都不显示（上游已经显示了 "No token usage"）。
 */
@Composable
fun CostStatsSection(costs: CostStats, modifier: Modifier = Modifier) {
    if (costs.totalTokens <= 0) return
    val unknownModel = stringResource(R.string.stats_page_unknown_model)
    val unknownProvider = stringResource(R.string.stats_page_unknown_provider)

    if (costs.totals.totalCost <= 0) {
        CostNoUsageCard(modifier = modifier.padding(horizontal = 8.dp))
        return
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp)) {
            Text(
                text = stringResource(R.string.stats_page_cost_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        }
        CostTotalsGrid(costs = costs, modifier = Modifier.padding(horizontal = 8.dp))
        CostTrendCard(costs = costs, modifier = Modifier.padding(horizontal = 8.dp))
        CostRankingCard(
            title = stringResource(R.string.stats_page_by_model),
            items = costs.byModel.map { (it.name ?: unknownModel) to it.cost },
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        CostRankingCard(
            title = stringResource(R.string.stats_page_by_provider),
            items = costs.byProvider.map { (it.name ?: unknownProvider) to it.cost },
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        CostRankingCard(
            title = stringResource(R.string.stats_page_by_source),
            items = costs.bySource.map { costSourceLabel(it.source) to it.cost },
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

/** 用量部分的 "By provider" 排行（按 token 数） */
@Composable
fun UsageByProviderCard(costs: CostStats, modifier: Modifier = Modifier) {
    val unknownProvider = stringResource(R.string.stats_page_unknown_provider)
    CostRankingCard(
        title = stringResource(R.string.stats_page_by_provider),
        items = costs.providerTokens.map { (it.name ?: unknownProvider) to it.totalTokens.toDouble() },
        valueText = { tokens -> formatStatsTokens(tokens.toLong()) },
        modifier = modifier,
    )
}

@Composable
private fun CostNoUsageCard(modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth(), colors = CustomColors.cardColorsOnSurfaceContainer) {
        Text(
            text = stringResource(R.string.stats_page_no_cost),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
        )
    }
}

@Composable
private fun CostTotalsGrid(costs: CostStats, modifier: Modifier = Modifier) {
    val totals = costs.totals
    val unpricedPercent = costs.unpricedPercent
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCard(
            modifier = Modifier.fillMaxWidth(),
            icon = HugeIcons.Dollar01,
            label = stringResource(R.string.stats_page_total_cost),
            value = formatTokenCost(totals.totalCost),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCard(
                modifier = Modifier.weight(1f),
                icon = HugeIcons.Upload02,
                label = stringResource(R.string.stats_page_input_cost),
                value = formatTokenCost(totals.inputCost),
            )
            StatCard(
                modifier = Modifier.weight(1f),
                icon = HugeIcons.Download04,
                label = stringResource(R.string.stats_page_output_cost),
                value = formatTokenCost(totals.outputCost),
            )
        }
        StatCard(
            modifier = Modifier.fillMaxWidth(),
            icon = HugeIcons.Zap,
            label = stringResource(R.string.stats_page_cached_cost),
            value = formatTokenCost(totals.cachedCost),
        )
        // 有一部分 token 的模型没设价格时提醒一句，否则总额会被当成全部花费
        if (unpricedPercent != null) {
            Text(
                text = stringResource(R.string.stats_page_unpriced_tokens, unpricedPercent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * 每天（全部范围时每月）的花费柱状图，点一根柱子在上方查看那天的输入、缓存和输出花费。
 * 样式和上游的用量柱状图一致，只是数值是金额。
 */
@Composable
private fun CostTrendCard(costs: CostStats, modifier: Modifier = Modifier) {
    var selectedIndex by rememberSaveable(costs.byMonth) { mutableStateOf<Int?>(null) }
    val selected = selectedIndex?.let { costs.points.getOrNull(it) }
    val dateFormatter = remember(costs.byMonth) {
        if (costs.byMonth) {
            DateTimeFormatter.ofPattern("yyyy-MM")
        } else {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        }
    }

    Card(modifier = modifier.fillMaxWidth(), colors = CustomColors.cardColorsOnSurfaceContainer) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(
                    if (costs.byMonth) R.string.stats_page_cost_monthly else R.string.stats_page_cost_daily
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            // 没点柱子时读数行显示整个范围的总计
            CostReadout(
                label = selected?.date?.format(dateFormatter)
                    ?: stringResource(R.string.stats_page_usage_period_total),
                inputCost = selected?.inputCost ?: costs.totals.inputCost,
                cachedCost = selected?.cachedCost ?: costs.totals.cachedCost,
                outputCost = selected?.outputCost ?: costs.totals.outputCost,
            )
            CostColumnChart(
                points = costs.points,
                byMonth = costs.byMonth,
                selectedIndex = selectedIndex,
                onSelect = { index -> selectedIndex = index.takeIf { it != selectedIndex } },
            )
        }
    }
}

@Composable
private fun CostReadout(label: String, inputCost: Double, cachedCost: Double, outputCost: Double) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = formatTokenCost(inputCost + cachedCost + outputCost),
            style = MaterialTheme.typography.headlineSmall,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                R.string.chat_message_usage_input to inputCost,
                R.string.chat_message_usage_cached to cachedCost,
                R.string.chat_message_usage_output to outputCost,
            ).forEach { (labelRes, cost) ->
                Text(
                    text = "${stringResource(labelRes)} ${formatTokenCost(cost)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CostColumnChart(
    points: List<CostPoint>,
    byMonth: Boolean,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colorScheme.onSurfaceVariant)
    val textMeasurer = rememberTextMeasurer()
    val axisMax = remember(points) { niceCeilCost(points.maxOfOrNull { it.totalCost } ?: 0.0) }
    val yLabels = remember(axisMax, labelStyle) {
        listOf(axisMax, axisMax / 2, 0.0).map { textMeasurer.measure(formatCostAxis(it), labelStyle) }
    }
    val xFormatter = remember(byMonth) { DateTimeFormatter.ofPattern(if (byMonth) "yyyy-MM" else "M/d") }
    val xLabels = remember(points, labelStyle) {
        val indexes = if (points.size >= 3) listOf(0, points.lastIndex / 2, points.lastIndex) else points.indices.toList()
        indexes.map { it to textMeasurer.measure(points[it].date.format(xFormatter), labelStyle) }
    }
    val axisWidth = (yLabels.maxOfOrNull { it.size.width } ?: 0).toFloat()

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .pointerInput(points.size, axisWidth) {
                detectTapGestures { offset ->
                    val plotLeft = axisWidth + 8.dp.toPx()
                    if (points.isEmpty() || offset.x < plotLeft) return@detectTapGestures
                    val slot = (size.width - plotLeft) / points.size
                    onSelect(((offset.x - plotLeft) / slot).toInt().coerceIn(points.indices))
                }
            },
    ) {
        val plotLeft = axisWidth + 8.dp.toPx()
        val xLabelHeight = (xLabels.maxOfOrNull { it.second.size.height } ?: 0) + 6.dp.toPx()
        val plotTop = yLabels.first().size.height / 2f
        val plotBottom = size.height - xLabelHeight
        val plotHeight = plotBottom - plotTop
        val plotWidth = size.width - plotLeft

        // 三条水平参考线：最大值、一半、0，细线、不抢数据的戏
        yLabels.forEachIndexed { index, label ->
            val y = plotTop + plotHeight * index / 2f
            drawLine(
                color = colorScheme.outlineVariant,
                start = Offset(plotLeft, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            drawText(label, topLeft = Offset(axisWidth - label.size.width, y - label.size.height / 2f))
        }

        if (points.isEmpty() || axisMax <= 0.0) return@Canvas
        val slot = plotWidth / points.size
        // 柱宽最多 24dp，相邻柱子之间留 2dp 空隙；90 天这种密集的范围空隙按比例缩小，柱子才不会细成线
        val gap = minOf(2.dp.toPx(), slot * 0.3f)
        val barWidth = minOf(24.dp.toPx(), slot - gap).coerceAtLeast(1f)
        val radius = minOf(4.dp.toPx(), barWidth / 2)
        points.forEachIndexed { index, point ->
            if (point.totalCost <= 0.0) return@forEachIndexed
            val height = (point.totalCost / axisMax * plotHeight).toFloat().coerceAtLeast(1.dp.toPx())
            val left = plotLeft + slot * index + (slot - barWidth) / 2
            val color = if (selectedIndex == null || selectedIndex == index) {
                colorScheme.primary
            } else {
                colorScheme.primary.copy(alpha = 0.35f)
            }
            // 顶端圆角，贴着基线的一端保持方角
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = left,
                        top = plotBottom - height,
                        right = left + barWidth,
                        bottom = plotBottom,
                        topLeftCornerRadius = CornerRadius(radius),
                        topRightCornerRadius = CornerRadius(radius),
                        bottomLeftCornerRadius = CornerRadius.Zero,
                        bottomRightCornerRadius = CornerRadius.Zero,
                    )
                )
            }
            drawPath(path, color)
        }

        xLabels.forEach { (index, label) ->
            val center = plotLeft + slot * (index + 0.5f)
            val x = (center - label.size.width / 2f).coerceIn(plotLeft, size.width - label.size.width)
            drawText(label, topLeft = Offset(x, size.height - label.size.height))
        }
    }
}

/** 单色横向条形排行，条长按第一名缩放，右侧标出数值和占比 */
@Composable
private fun CostRankingCard(
    title: String,
    items: List<Pair<String, Double>>,
    modifier: Modifier = Modifier,
    valueText: (Double) -> String = { formatTokenCost(it) },
) {
    val otherLabel = stringResource(R.string.stats_page_other)
    val rows = remember(items, otherLabel) {
        val sorted = items.filter { it.second > 0 }.sortedByDescending { it.second }
        if (sorted.size <= RANKING_LIMIT) {
            sorted
        } else {
            sorted.take(RANKING_LIMIT - 1) + (otherLabel to sorted.drop(RANKING_LIMIT - 1).sumOf { it.second })
        }
    }
    if (rows.isEmpty()) return
    val total = rows.sumOf { it.second }
    val max = rows.maxOf { it.second }

    Card(modifier = modifier.fillMaxWidth(), colors = CustomColors.cardColorsOnSurfaceContainer) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            rows.forEach { (label, value) ->
                RankingRow(
                    label = label,
                    valueText = valueText(value),
                    fraction = if (max > 0.0) (value / max).toFloat() else 0f,
                    share = if (total > 0.0) (value / total).toFloat() else 0f,
                )
            }
        }
    }
}

@Composable
private fun RankingRow(label: String, valueText: String, fraction: Float, share: Float) {
    val barColor = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$valueText · ${"%.0f".format(share * 100)}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val width = (size.width * fraction).coerceAtLeast(size.height)
            val radius = CornerRadius(minOf(4.dp.toPx(), size.height / 2))
            // 起点贴着左侧基线保持方角，末端圆角
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = width,
                        bottom = size.height,
                        topLeftCornerRadius = CornerRadius.Zero,
                        bottomLeftCornerRadius = CornerRadius.Zero,
                        topRightCornerRadius = radius,
                        bottomRightCornerRadius = radius,
                    )
                )
            }
            drawPath(path, barColor)
        }
    }
}

@Composable
private fun costSourceLabel(source: String): String {
    val usageSource = UsageSource.entries.find { it.name == source } ?: return source
    return stringResource(
        when (usageSource) {
            UsageSource.CHAT -> R.string.stats_page_source_chat
            UsageSource.COMPRESSION -> R.string.stats_page_source_compression
            UsageSource.TITLE -> R.string.stats_page_source_title
            UsageSource.SUGGESTION -> R.string.stats_page_source_suggestion
            UsageSource.TRANSLATION -> R.string.stats_page_source_translation
            UsageSource.MEMORY -> R.string.stats_page_source_memory
            UsageSource.OCR -> R.string.stats_page_source_ocr
            UsageSource.LOREBOOK -> R.string.stats_page_source_lorebook
            UsageSource.TOOL_APPROVAL -> R.string.stats_page_source_tool_approval
        }
    )
}

// 和上游 StatsPage 的 formatTokens 一致；那边是 private 的
private fun formatStatsTokens(count: Long): String = when {
    count >= 1_000_000_000 -> "%.2fB".format(count / 1_000_000_000.0)
    count >= 1_000_000 -> "%.2fM".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1fK".format(count / 1_000.0)
    else -> count.toString()
}

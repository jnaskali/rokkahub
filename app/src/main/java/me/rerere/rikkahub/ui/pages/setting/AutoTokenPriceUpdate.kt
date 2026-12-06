package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.TokenPrice
import me.rerere.rikkahub.data.ai.TokenPriceChange
import me.rerere.rikkahub.data.ai.syncTokenPrices
import me.rerere.rikkahub.data.ai.toShortString
import me.rerere.rikkahub.data.ai.withTokenPrice
import me.rerere.rikkahub.data.remote.TokenPriceFetcher
import org.koin.compose.koinInject

/**
 * 自动更新这个提供商的模型价格（只对模型列表接口带价格的提供商生效）。
 *
 * 没有价格的模型直接填上；价格和提供商当前报的不一样的模型列出来问用户，覆盖还是保留。
 * 选择保留的模型标上 [Model.pricesPinned]，以后不再自动更新，也不再询问。
 *
 * 打开页面时拉一次价格；之后只有增删模型或改动 [Model.pricesPinned] 才会重新比对，用的是同一次拉到的结果。
 */
@Composable
fun AutoTokenPriceUpdate(
    provider: ProviderSetting,
    onEdit: (ProviderSetting) -> Unit,
) {
    val fetcher = koinInject<TokenPriceFetcher>()
    val source = remember(provider) { fetcher.sourceOf(provider) } ?: return
    val currentProvider by rememberUpdatedState(provider)
    val currentOnEdit by rememberUpdatedState(onEdit)

    var fetched by remember(provider.id) { mutableStateOf<Map<String, TokenPrice>?>(null) }
    var changes by remember(provider.id) { mutableStateOf<List<TokenPriceChange>>(emptyList()) }

    val trigger = provider.models.map { it.id to it.pricesPinned }
    LaunchedEffect(trigger) {
        if (provider.models.none { !it.pricesPinned }) return@LaunchedEffect
        val prices = fetched ?: runCatching {
            fetcher.fetch(provider as ProviderSetting.ApiKey, source)
        }.getOrNull()?.also { fetched = it } ?: return@LaunchedEffect

        val sync = syncTokenPrices(provider.models, prices)
        changes = sync.changes
        if (sync.fills.isNotEmpty()) {
            currentOnEdit(provider.copyProvider(models = provider.models.map { model ->
                sync.fills.find { it.id == model.id } ?: model
            }))
        }
    }

    if (changes.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { changes = emptyList() },
            confirmButton = {
                TextButton(
                    onClick = {
                        val byId = changes.associateBy { it.modelId }
                        currentOnEdit(currentProvider.copyProvider(models = currentProvider.models.map { model ->
                            byId[model.id]?.let { model.withTokenPrice(it.to) } ?: model
                        }))
                        changes = emptyList()
                    }
                ) {
                    Text(stringResource(R.string.setting_provider_page_price_changes_overwrite))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val ids = changes.map { it.modelId }.toSet()
                        currentOnEdit(currentProvider.copyProvider(models = currentProvider.models.map { model ->
                            if (model.id in ids) model.copy(pricesPinned = true) else model
                        }))
                        changes = emptyList()
                    }
                ) {
                    Text(stringResource(R.string.setting_provider_page_price_changes_keep))
                }
            },
            text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.setting_provider_page_price_changes_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.setting_provider_page_price_changes_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // 模型多的时候整个对话框内容一起滚动
                changes.forEach { change ->
                    val model = provider.models.find { it.id == change.modelId }
                    PriceChangeItem(
                        name = model?.displayName?.ifBlank { null } ?: model?.modelId.orEmpty(),
                        from = change.from,
                        to = change.to,
                    )
                }
            }
            },
        )
    }
}

// 输入 / 缓存 / 输出
@Composable
private fun PriceChangeItem(name: String, from: TokenPrice, to: TokenPrice) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
        )
        Text(
            text = "${from.toShortString()} → ${to.toShortString()}",
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
        )
    }
}

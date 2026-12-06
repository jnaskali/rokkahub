package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import me.rerere.ai.provider.Model
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.uuid.Uuid
import me.rerere.rikkahub.R

/**
 * 模型价格：每百万 token 的美元价格，留空表示不计算花费。
 * 输入框只在合法的非负数时写回模型，输入中的 "1." 这类中间状态不会打断输入。
 */
@Composable
fun ModelTokenPriceEditor(
    model: Model,
    onModelChange: (Model) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.setting_provider_page_token_price),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.setting_provider_page_token_price_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PriceField(
                modelId = model.id,
                value = model.inputPrice,
                label = stringResource(R.string.setting_provider_page_token_price_input),
                onValueChange = { onModelChange(model.copy(inputPrice = it)) },
                modifier = Modifier.weight(1f),
            )
            PriceField(
                modelId = model.id,
                value = model.cachedInputPrice,
                label = stringResource(R.string.setting_provider_page_token_price_cached),
                onValueChange = { onModelChange(model.copy(cachedInputPrice = it)) },
                modifier = Modifier.weight(1f),
            )
            PriceField(
                modelId = model.id,
                value = model.outputPrice,
                label = stringResource(R.string.setting_provider_page_token_price_output),
                onValueChange = { onModelChange(model.copy(outputPrice = it)) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// 只认非负的有限数；空字符串表示清除
private fun String.parsePrice(): Double? = toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

@Composable
private fun PriceField(
    value: Double?,
    label: String,
    modelId: Uuid,
    onValueChange: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 文本只在打开时取一次模型的值：每次写回都重置的话 "0." 会被改回 "0.0"，没法接着输
    var text by remember(modelId) { mutableStateOf(value?.toString() ?: "") }

    OutlinedTextField(
        value = text,
        onValueChange = { new ->
            text = new
            if (new.isBlank()) {
                onValueChange(null)
            } else {
                new.parsePrice()?.let(onValueChange)
            }
        },
        label = { Text(label) },
        prefix = { Text("$") },
        supportingText = { Text("/ 1M tokens") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        isError = text.isNotBlank() && text.parsePrice() == null,
        modifier = modifier,
    )
}

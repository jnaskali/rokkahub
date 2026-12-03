package me.rerere.rikkahub.ui.pages.setting.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.NetworkSetting
import me.rerere.rikkahub.ui.components.ui.CardGroup

/**
 * OpenRouter 应用标识：请求里的 X-Title / HTTP-Referer，留空则不发送对应请求头
 */
@Composable
fun OpenRouterIdentityGroup(
    networkSetting: NetworkSetting,
    onUpdate: (NetworkSetting) -> Unit,
) {
    val defaults = NetworkSetting()
    CardGroup(
        title = {
            Text(stringResource(R.string.setting_page_preferences_network_openrouter))
        },
    ) {
        formItem {
            OutlinedTextField(
                value = networkSetting.openRouterAppTitle,
                onValueChange = { onUpdate(networkSetting.copy(openRouterAppTitle = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.setting_page_preferences_network_openrouter_title)) },
                supportingText = {
                    Text(stringResource(R.string.setting_page_preferences_network_openrouter_desc))
                },
                singleLine = true,
            )
            OutlinedTextField(
                value = networkSetting.openRouterAppUrl,
                onValueChange = { onUpdate(networkSetting.copy(openRouterAppUrl = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.setting_page_preferences_network_openrouter_url)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                singleLine = true,
            )
            TextButton(
                onClick = {
                    onUpdate(
                        networkSetting.copy(
                            openRouterAppTitle = defaults.openRouterAppTitle,
                            openRouterAppUrl = defaults.openRouterAppUrl,
                        )
                    )
                },
                modifier = Modifier.align(Alignment.End),
                enabled = networkSetting.openRouterAppTitle != defaults.openRouterAppTitle ||
                    networkSetting.openRouterAppUrl != defaults.openRouterAppUrl,
            ) {
                Text(stringResource(R.string.setting_model_page_reset_to_default))
            }
        }
    }
}

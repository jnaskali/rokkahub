package me.rerere.rikkahub.ui.pages.assistant.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.ui.components.ui.CardGroup

/**
 * The alternative greetings of the assistant, laid out like the preset messages above it.
 * The role dropdown gives way to buttons moving the greeting up and down: the order here is the
 * order of the branches in the chat.
 */
@Composable
internal fun AlternateGreetingsSection(
    assistant: Assistant,
    onUpdate: (Assistant) -> Unit,
) {
    SectionHeader(
        title = stringResource(R.string.assistant_page_alternate_greetings),
        description = stringResource(R.string.assistant_page_alternate_greetings_desc),
        action = {
            SectionAddButton(
                onClick = {
                    onUpdate(
                        assistant.copy(
                            alternateGreetings = assistant.alternateGreetings + ""
                        )
                    )
                }
            )
        },
    )
    CardGroup {
        assistant.alternateGreetings.forEachIndexed { index, greeting ->
            formItem {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            onUpdate(
                                assistant.copy(
                                    alternateGreetings = assistant.alternateGreetings.moved(index, index - 1)
                                )
                            )
                        },
                        enabled = index > 0,
                    ) {
                        Icon(
                            HugeIcons.ArrowUp01,
                            stringResource(R.string.assistant_page_alternate_greeting_move_up)
                        )
                    }
                    IconButton(
                        onClick = {
                            onUpdate(
                                assistant.copy(
                                    alternateGreetings = assistant.alternateGreetings.moved(index, index + 1)
                                )
                            )
                        },
                        enabled = index < assistant.alternateGreetings.lastIndex,
                    ) {
                        Icon(
                            HugeIcons.ArrowDown01,
                            stringResource(R.string.assistant_page_alternate_greeting_move_down)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            onUpdate(
                                assistant.copy(
                                    alternateGreetings = assistant.alternateGreetings.filterIndexed { i, _ ->
                                        i != index
                                    }
                                )
                            )
                        }
                    ) {
                        Icon(HugeIcons.Cancel01, stringResource(R.string.delete))
                    }
                }
                OutlinedTextField(
                    value = greeting,
                    onValueChange = { text ->
                        onUpdate(
                            assistant.copy(
                                alternateGreetings = assistant.alternateGreetings.mapIndexed { i, greeting ->
                                    if (i == index) {
                                        text
                                    } else {
                                        greeting
                                    }
                                }
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 6
                )
            }
        }
    }
}

private fun <T> List<T>.moved(fromIndex: Int, toIndex: Int): List<T> = toMutableList().apply {
    add(toIndex, removeAt(fromIndex))
}

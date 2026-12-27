package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.Lang
import com.example.data.cloud.AppRole
import com.example.data.cloud.RideMessage
import com.example.data.formatClock
import com.example.data.roleStringsFor
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideChatSheet(
    lang: Lang,
    counterpartyName: String,
    myRole: AppRole,
    currentUserId: String,
    messages: List<RideMessage>,
    onSendMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val r = roleStringsFor(lang)
    val extras = LocalFahrExtras.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    val quickReplies = if (myRole == AppRole.DRIVER) r.chatQuickRepliesDriver else r.chatQuickRepliesRider
    val title = if (myRole == AppRole.DRIVER) r.chatTitleRider(counterpartyName) else r.chatTitleDriver(counterpartyName)

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = FahrSpace.margin)
                .padding(bottom = FahrSpace.inset),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .testTag("close_chat_button")
                        .semantics { contentDescription = r.chatCloseA11y },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = r.chatEmpty,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extras.mutedForeground,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = FahrSpace.item),
                    verticalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 300.dp),
                ) {
                    items(messages, key = { it.id.ifBlank { "${it.senderId}-${it.text}-${it.createdAt?.nanoseconds}" } }) { msg ->
                        val isMine = msg.senderId == currentUserId
                        val bg = if (isMine) extras.signFill else extras.cardContainer
                        val fg = if (isMine) extras.signInk else MaterialTheme.colorScheme.onBackground
                        val timeText = msg.createdAt?.toDate()?.time?.let { formatClock(it) }.orEmpty()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(FahrRadius.control),
                                color = bg,
                                border = if (isMine) null else extras.depthBorder,
                                modifier = Modifier.widthIn(max = 280.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = FahrSpace.item, vertical = FahrSpace.stack),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = fg,
                                    )
                                    if (timeText.isNotEmpty()) {
                                        Text(
                                            text = timeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg.copy(alpha = 0.7f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = FahrSpace.stack),
            ) {
                items(quickReplies) { phrase ->
                    AssistChip(
                        onClick = { onSendMessage(phrase) },
                        label = { Text(phrase) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(r.chatPlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .testTag("chat_message_input")
                        .weight(1f),
                )
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier
                        .testTag("chat_send_button")
                        .semantics { contentDescription = r.chatSendA11y },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onBackground else extras.mutedForeground,
                    )
                }
            }
            Spacer(modifier = Modifier.height(FahrSpace.inline))
        }
    }
}

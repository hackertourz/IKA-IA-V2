package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.ConversationEntity
import com.example.ui.theme.DrawerSurface
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHairline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.IvoryText
import com.example.ui.theme.MetallicGoldBrush
import com.example.ui.theme.NotoSansFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TerracottaError
import java.util.Calendar

@Composable
fun HistoryDrawerContent(
    conversations: List<ConversationEntity>,
    activeConversationId: String?,
    language: AppLanguage,
    largeText: Boolean,
    autoSpeak: Boolean,
    showCloseButton: Boolean,
    onCloseClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleLargeText: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<ConversationEntity?>(null) }

    val grouped = remember(conversations, language) {
        groupConversationsByDate(conversations, language)
    }

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(304.dp),
        color = DrawerSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Brand header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IkaLogoMedallion(size = 42.dp, borderWidth = 1.5.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontFamily = NotoSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = IvoryText,
                                    letterSpacing = 1.sp
                                )
                            ) {
                                append("IKA ")
                            }
                            withStyle(
                                SpanStyle(
                                    fontFamily = NotoSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldPrimary,
                                    letterSpacing = 1.sp
                                )
                            ) {
                                append("IA")
                            }
                        },
                        fontSize = 20.sp
                    )
                    Text(
                        text = stringResource(R.string.brand_location),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showCloseButton) {
                    IconButton(
                        onClick = onCloseClick,
                        modifier = Modifier.testTag("close_drawer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_drawer),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Prominent gold New Conversation button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("new_chat_drawer_button")
                    .clip(RoundedCornerShape(18.dp))
                    .background(MetallicGoldBrush)
                    .clickable(onClick = onNewChatClick),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = ObsidianBlack,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = if (language == AppLanguage.BAMBARA) "Kuma kura" else "Nouvelle discussion",
                        style = MaterialTheme.typography.labelLarge,
                        color = ObsidianBlack,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // History List
            if (conversations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = GoldPrimary.copy(alpha = 0.55f),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (language == AppLanguage.BAMBARA) {
                                "Kuma tɛ i ka tariku kɔnɔ fɔlɔ."
                            } else {
                                "Vos conversations apparaîtront ici."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    grouped.forEach { (label, itemsInGroup) ->
                        item(key = "header_$label") {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary,
                                modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 4.dp)
                            )
                        }
                        items(itemsInGroup, key = { it.id }) { conv ->
                            val isActive = conv.id == activeConversationId
                            HistoryConversationRow(
                                conversation = conv,
                                isActive = isActive,
                                onClick = { onSelectConversation(conv.id) },
                                onDeleteClick = { pendingDelete = conv }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            // Accessibility & Language Preferences Section
            DrawerSettingActionRow(
                icon = Icons.Rounded.Translate,
                title = if (language == AppLanguage.BAMBARA) "Kan : Bamanankan" else "Langue : Français",
                trailingText = if (language == AppLanguage.BAMBARA) "FR" else "BM",
                onClick = onToggleLanguage,
                testTag = "drawer_language_row"
            )

            DrawerSwitchRow(
                icon = Icons.Rounded.FormatSize,
                title = if (language == AppLanguage.BAMBARA) "Sɛbɛnni belebele" else "Grand texte",
                checked = largeText,
                onCheckedChange = { onToggleLargeText() },
                testTag = "drawer_large_text_switch"
            )

            DrawerSwitchRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = if (language == AppLanguage.BAMBARA) "Jaabi kalan i yɛrɛ la" else "Lecture auto",
                checked = autoSpeak,
                onCheckedChange = { onToggleAutoSpeak() },
                testTag = "drawer_auto_speak_switch"
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Gemini · Firebase AI Logic",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 8.dp, top = 4.dp)
            )
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (language == AppLanguage.BAMBARA) {
                        "Kuma nin jɔsi ?"
                    } else {
                        "Supprimer cette discussion ?"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldBright
                )
            },
            text = {
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteConversation(target.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_conversation")
                ) {
                    Text(
                        text = if (language == AppLanguage.BAMBARA) "A jɔsi" else "Supprimer",
                        color = TerracottaError,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(
                        text = if (language == AppLanguage.BAMBARA) "Dabila" else "Annuler",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )
    }
}

@Composable
private fun HistoryConversationRow(
    conversation: ConversationEntity,
    isActive: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_item_${conversation.id}")
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) GoldContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        border = if (isActive) BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f))
        else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = null,
                tint = if (isActive) GoldBright else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = conversation.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isActive) GoldBright else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("delete_history_${conversation.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.cd_delete_conversation),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun DrawerSettingActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    trailingText: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = GoldPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = GoldContainer,
            border = BorderStroke(1.dp, GoldHairline)
        ) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = GoldBright,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun DrawerSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = GoldPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = GoldPrimary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

private fun groupConversationsByDate(
    conversations: List<ConversationEntity>,
    language: AppLanguage
): List<Pair<String, List<ConversationEntity>>> {
    val startOfToday = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L

    val todayLabel = if (language == AppLanguage.BAMBARA) "Bi" else "Aujourd'hui"
    val yesterdayLabel = if (language == AppLanguage.BAMBARA) "Kunu" else "Hier"
    val earlierLabel = if (language == AppLanguage.BAMBARA) "Fɔlɔ" else "Plus tôt"

    val today = conversations.filter { it.updatedAt >= startOfToday }
    val yesterday = conversations.filter { it.updatedAt in startOfYesterday until startOfToday }
    val earlier = conversations.filter { it.updatedAt < startOfYesterday }

    return buildList {
        if (today.isNotEmpty()) add(todayLabel to today)
        if (yesterday.isNotEmpty()) add(yesterdayLabel to yesterday)
        if (earlier.isNotEmpty()) add(earlierLabel to earlier)
    }
}

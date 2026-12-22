package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.MessageEntity
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHairline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MetallicGoldBrush
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.UserBubbleSurface

@Composable
fun UserMessageBubble(
    message: MessageEntity,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 6.dp,
                bottomStart = 22.dp,
                bottomEnd = 22.dp
            ),
            color = UserBubbleSurface,
            border = BorderStroke(1.dp, GoldHairline)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (message.isVoiceInput) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GoldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun AssistantMessageBlock(
    message: MessageEntity,
    isSpeaking: Boolean,
    onPlayClick: () -> Unit,
    onCopyClick: () -> Unit,
    onTranslateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = AppLanguage.fromCode(message.languageCode)
    val playLabel = if (isSpeaking) {
        if (lang == AppLanguage.BAMBARA) "A jɔ" else "Arrêter"
    } else {
        if (lang == AppLanguage.BAMBARA) "Lamɛn" else "Écouter"
    }
    val translateTarget = if (lang == AppLanguage.BAMBARA) "FR" else "BM"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            IkaLogoMedallion(size = 32.dp, borderWidth = 1.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "IKA IA",
                style = MaterialTheme.typography.titleSmall,
                color = GoldBright,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = GoldContainer
            ) {
                Text(
                    text = lang.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 22.dp,
                bottomStart = 22.dp,
                bottomEnd = 22.dp
            ),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                color = if (isSpeaking) GoldPrimary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                RichProseText(text = message.content)

                Spacer(modifier = Modifier.height(14.dp))

                // Accessible Voice-First Action Row (large 48dp+ touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Prominent voice playback button for limited-literacy users
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("play_voice_button_${message.id}")
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (isSpeaking) MetallicGoldBrush
                                else androidx.compose.ui.graphics.SolidColor(GoldContainer)
                            )
                            .clickable(onClick = onPlayClick)
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isSpeaking) {
                                SpeakingBarsIcon(tint = ObsidianBlack)
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.cd_stop_voice),
                                    tint = ObsidianBlack,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_play_voice),
                                    tint = GoldBright,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = playLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSpeaking) ObsidianBlack else GoldBright
                            )
                        }
                    }

                    // Quick Translate pill (BM <-> FR)
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("translate_button_${message.id}")
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onTranslateClick),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = stringResource(R.string.cd_translate_message),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = translateTarget,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = onCopyClick,
                        modifier = Modifier.testTag("copy_button_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_message),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StreamingAssistantBubble(
    partialText: String,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            IkaLogoMedallion(size = 32.dp, borderWidth = 1.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "IKA IA",
                style = MaterialTheme.typography.titleSmall,
                color = GoldBright
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 22.dp,
                bottomStart = 22.dp,
                bottomEnd = 22.dp
            ),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, GoldHairline)
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                RichProseText(text = partialText)
            }
        }
    }
}

@Composable
private fun SpeakingBarsIcon(tint: androidx.compose.ui.graphics.Color) {
    val transition = rememberInfiniteTransition(label = "voiceBars")
    val b1 by transition.animateFloat(0.35f, 1f, infiniteRepeatable(tween(340), RepeatMode.Reverse), "b1")
    val b2 by transition.animateFloat(0.9f, 0.3f, infiniteRepeatable(tween(420), RepeatMode.Reverse), "b2")
    val b3 by transition.animateFloat(0.45f, 1f, infiniteRepeatable(tween(300), RepeatMode.Reverse), "b3")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = Modifier.height(16.dp)
    ) {
        listOf(b1, b2, b3).forEach { factor ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((16 * factor).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tint)
            )
        }
    }
}

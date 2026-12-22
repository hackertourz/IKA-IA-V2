package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.DefaultQuickTopics
import com.example.data.model.QuickTopic
import com.example.data.model.TopicKey
import com.example.ui.components.IkaLogoMedallion
import com.example.ui.theme.CardGoldBorderBrush
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.FarmAccent
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldHairline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.HealthAccent
import com.example.ui.theme.IvoryText
import com.example.ui.theme.LearnAccent
import com.example.ui.theme.MetallicGoldBrush
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TradeAccent
import com.example.ui.theme.WarmMutedText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeView(
    language: AppLanguage,
    onVoiceStartClick: () -> Unit,
    onTypeStartClick: () -> Unit,
    onTopicClick: (QuickTopic) -> Unit,
    modifier: Modifier = Modifier
) {
    val question = if (language == AppLanguage.BAMBARA) {
        "N bɛ se k'i dɛmɛ cogo di bi ?"
    } else {
        "Comment puis-je vous aider aujourd'hui ?"
    }
    val voiceTitle = if (language == AppLanguage.BAMBARA) "Kuma ni IKA ye" else "Parler avec IKA"
    val voiceSub = if (language == AppLanguage.BAMBARA) {
        "Bamanankan wala Français"
    } else {
        "Enregistrez votre voix directement"
    }
    val writeTitle = if (language == AppLanguage.BAMBARA) "Sɛbɛnni kɛ" else "Écrire un message"
    val writeSub = if (language == AppLanguage.BAMBARA) {
        "Ɲininka kɛ sɛbɛnni na"
    } else {
        "Posez votre question par écrit"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        GoldPrimary.copy(alpha = 0.14f),
                        ObsidianBlack.copy(alpha = 0.96f),
                        ObsidianBlack
                    ),
                    radius = 900f
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            IkaLogoMedallion(
                size = 86.dp,
                borderWidth = 1.5.dp,
                glow = true
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = question,
                style = MaterialTheme.typography.headlineMedium,
                color = WarmMutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 360.dp)
            )

            Spacer(modifier = Modifier.height(30.dp))

            // Primary Hero Card 1: "Kuma ni IKA ye" with solid glowing gold mic circle
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("welcome_voice_button")
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onVoiceStartClick),
                shape = RoundedCornerShape(24.dp),
                color = CharcoalSurface,
                border = BorderStroke(1.dp, CardGoldBorderBrush)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(MetallicGoldBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = ObsidianBlack,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = voiceTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = IvoryText,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = voiceSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmMutedText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary Hero Card 2: "Sɛbɛnni kɛ" with dark gold-outlined chat circle
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("welcome_write_button")
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onTypeStartClick),
                shape = RoundedCornerShape(24.dp),
                color = CharcoalSurface,
                border = BorderStroke(1.dp, GoldHairline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(ObsidianBlack.copy(alpha = 0.35f))
                            .border(1.4.dp, GoldPrimary.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = GoldBright,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = writeTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = IvoryText,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = writeSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmMutedText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Clean, subtle compact topic chips for quick Bamako/Mali questions
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DefaultQuickTopics.forEach { topic ->
                    CompactTopicChip(
                        topic = topic,
                        language = language,
                        onClick = { onTopicClick(topic) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactTopicChip(
    topic: QuickTopic,
    language: AppLanguage,
    onClick: () -> Unit
) {
    val (icon, accent) = topicVisuals(topic.key)
    val label = if (language == AppLanguage.BAMBARA) topic.labelBm else topic.labelFr

    Surface(
        modifier = Modifier
            .height(48.dp)
            .testTag("topic_card_${topic.key.name.lowercase()}")
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = CharcoalSurface,
        border = BorderStroke(1.dp, GoldHairline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = WarmMutedText
            )
        }
    }
}

private fun topicVisuals(key: TopicKey): Pair<ImageVector, Color> = when (key) {
    TopicKey.HEALTH -> Icons.Rounded.Favorite to HealthAccent
    TopicKey.AGRICULTURE -> Icons.Rounded.Eco to FarmAccent
    TopicKey.COMMERCE -> Icons.Rounded.Storefront to TradeAccent
    TopicKey.LEARNING -> Icons.AutoMirrored.Rounded.MenuBook to LearnAccent
}

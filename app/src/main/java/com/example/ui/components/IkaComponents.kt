package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHairline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.IvoryText
import com.example.ui.theme.MetallicGoldBrush
import com.example.ui.theme.NotoSansFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SubtleGoldBorderBrush
import com.example.ui.theme.TrueBlack

@Composable
fun IkaLogoMedallion(
    size: Dp,
    modifier: Modifier = Modifier,
    borderWidth: Dp = 1.2.dp,
    glow: Boolean = false
) {
    val cornerRadius = (size.value * 0.28f).dp
    val transition = rememberInfiniteTransition(label = "logoGlow")
    val pulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val glowAlpha by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Box(
        modifier = modifier.size(if (glow) size + 20.dp else size),
        contentAlignment = Alignment.Center
    ) {
        if (glow) {
            Box(
                modifier = Modifier
                    .size(size + 12.dp)
                    .scale(pulse)
                    .alpha(glowAlpha)
                    .clip(RoundedCornerShape(cornerRadius + 4.dp))
                    .border(
                        width = 1.5.dp,
                        brush = SubtleGoldBorderBrush,
                        shape = RoundedCornerShape(cornerRadius + 4.dp)
                    )
            )
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(TrueBlack)
                .border(
                    width = borderWidth,
                    brush = SubtleGoldBorderBrush,
                    shape = RoundedCornerShape(cornerRadius)
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_ika_logo),
                contentDescription = stringResource(R.string.cd_ika_logo),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.92f)
                    .clip(RoundedCornerShape(cornerRadius))
            )
        }
    }
}

@Composable
fun IkaTopBar(
    language: AppLanguage,
    showMenuButton: Boolean,
    conversationCount: Int,
    onMenuClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onToggleLanguage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
        tonalElevation = 0.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showMenuButton) {
                    Box(contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = onMenuClick,
                            modifier = Modifier.testTag("history_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = stringResource(R.string.cd_open_history),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (conversationCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 12.dp, end = 12.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(GoldPrimary)
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Exact IKA IA Header Lockup: Rounded-square gold circuit logo + "IKA" white + "IA" gold
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (showMenuButton) Arrangement.Center else Arrangement.Start
                ) {
                    IkaLogoMedallion(size = 42.dp, borderWidth = 1.2.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontFamily = NotoSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = IvoryText,
                                    letterSpacing = 1.2.sp
                                )
                            ) {
                                append("IKA ")
                            }
                            withStyle(
                                SpanStyle(
                                    fontFamily = NotoSansFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldPrimary,
                                    letterSpacing = 1.2.sp
                                )
                            ) {
                                append("IA")
                            }
                        },
                        fontSize = 21.sp
                    )
                }

                // Compact BM/FR quick switch pill
                Surface(
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("language_toggle_button")
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onToggleLanguage),
                    shape = RoundedCornerShape(24.dp),
                    color = GoldContainer,
                    border = BorderStroke(1.dp, GoldHairline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        LanguagePillSegment(
                            label = "BM",
                            active = language == AppLanguage.BAMBARA
                        )
                        LanguagePillSegment(
                            label = "FR",
                            active = language == AppLanguage.FRENCH
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                IconButton(
                    onClick = onNewChatClick,
                    modifier = Modifier.testTag("new_chat_top_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_new_chat),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}

@Composable
private fun LanguagePillSegment(label: String, active: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) GoldPrimary else ObsidianBlack.copy(alpha = 0f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (active) ObsidianBlack else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun RichProseText(
    text: String,
    modifier: Modifier = Modifier
) {
    val bodyStyle = MaterialTheme.typography.bodyLarge
    val textColor = MaterialTheme.colorScheme.onSurface
    val lines = text.trim().lines()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        lines.forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
            } else {
                val isBullet = line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ")
                val isHeading = line.startsWith("#")
                val cleaned = when {
                    isBullet -> line.drop(2).trim()
                    isHeading -> line.trimStart('#').trim()
                    else -> line
                }
                val annotated = buildAnnotatedString {
                    var cursor = 0
                    val boldPattern = Regex("\\*\\*(.+?)\\*\\*")
                    boldPattern.findAll(cleaned).forEach { match ->
                        if (match.range.first > cursor) {
                            append(cleaned.substring(cursor, match.range.first))
                        }
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = GoldBright)) {
                            append(match.groupValues[1])
                        }
                        cursor = match.range.last + 1
                    }
                    if (cursor < cleaned.length) {
                        append(cleaned.substring(cursor))
                    }
                }

                if (isBullet) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 10.dp, end = 10.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(GoldPrimary)
                        )
                        Text(
                            text = annotated,
                            style = bodyStyle,
                            color = textColor
                        )
                    }
                } else {
                    Text(
                        text = annotated,
                        style = if (isHeading) MaterialTheme.typography.titleMedium else bodyStyle,
                        color = if (isHeading) GoldBright else textColor
                    )
                }
            }
        }
    }
}

@Composable
fun GoldThinkingIndicator(
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "thinking")
    val dot1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(700, delayMillis = 0), RepeatMode.Reverse),
        label = "d1"
    )
    val dot2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(700, delayMillis = 180), RepeatMode.Reverse),
        label = "d2"
    )
    val dot3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(700, delayMillis = 360), RepeatMode.Reverse),
        label = "d3"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IkaLogoMedallion(size = 34.dp, borderWidth = 1.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(dot1, dot2, dot3).forEach { alpha ->
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(alpha)
                            .clip(CircleShape)
                            .background(MetallicGoldBrush)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (language == AppLanguage.BAMBARA) {
                        "IKA IA bɛ miiri…"
                    } else {
                        "IKA IA réfléchit…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
